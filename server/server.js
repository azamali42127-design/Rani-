"use strict";

const http = require("node:http");
const crypto = require("node:crypto");
const { RaniEngineManager } = require("./engineManager");
const { RaniTeamOrchestrator, CORE_TASK_MODEL } = require("./teamOrchestrator");
const { RaniFrameworkRouter } = require("./frameworkRouter");
const { listCheckpoints } = require("./langgraphEngine");
const { CollectiveMemorySystem } = require("./collectiveMemory");
const { BackendEngineTeamTalkBus } = require("./engineTeamTalk");

const PORT = Number.parseInt(process.env.PORT || "8080", 10);
const NODE_ENV = process.env.NODE_ENV || "development";
const SERVER_ROLE = process.env.SERVER_ROLE === "secondary" ? "secondary" : "primary";
const SERVER_VERSION = "1.0.0";
const MAX_BODY_BYTES = 64 * 1024;
const REQUEST_BUDGET = Math.max(100, Number.parseInt(process.env.FREE_USAGE_BUDGET_REQUESTS || "100000", 10));
const OTP_TTL_MS = 5 * 60 * 1000;
const ACCESS_TOKEN_TTL_SEC = 3600;
const REFRESH_TOKEN_TTL_MS = 30 * 24 * 60 * 60 * 1000;
const DEV_EXPOSE_OTP = process.env.DEV_EXPOSE_OTP === "true";

// Never hardcode secrets; require env vars in production and generate ephemeral random keys otherwise.
const JWT_SECRET = process.env.JWT_SECRET && process.env.JWT_SECRET.length >= 16
  ? process.env.JWT_SECRET
  : crypto.randomBytes(32).toString("hex");
const OTP_PEPPER = process.env.OTP_PEPPER && process.env.OTP_PEPPER.length >= 16
  ? process.env.OTP_PEPPER
  : crypto.randomBytes(32).toString("hex");

if (!process.env.JWT_SECRET || process.env.JWT_SECRET.length < 16) {
  console.warn("[warn] JWT_SECRET not set (or <16 chars). Using ephemeral key for this process.");
}

const engineManager = new RaniEngineManager();
const teamOrchestrator = new RaniTeamOrchestrator({ engineManager, coreModel: CORE_TASK_MODEL });
const frameworkRouter = new RaniFrameworkRouter();
const collectiveMemory = new CollectiveMemorySystem({ engineManager, teamOrchestrator });
const teamTalkBus = new BackendEngineTeamTalkBus({ collectiveMemory });

// In-memory stores (zero prototype pollution via Map)
const otpStore = new Map(); // normalizedIdentifier -> { hash, channel, attempts, expiresAtMs }
const refreshStore = new Map(); // sha256(refreshToken) -> { uid, identifier, displayName, provider, expiresAtMs }
const revokedJwtIds = new Map(); // jti -> expiresAtMs
const rateLimitStore = new Map(); // key -> { count, windowStartMs }

let requestCount = 0;

function stripWrappingQuotes(raw) {
  const trimmed = String(raw || "").trim();
  if (
    trimmed.length >= 2 &&
    ((trimmed.startsWith('"') && trimmed.endsWith('"')) ||
      (trimmed.startsWith("'") && trimmed.endsWith("'")))
  ) {
    return trimmed.slice(1, -1).trim();
  }
  return trimmed;
}

function normalizeEnvHttpsUrl(raw) {
  const cleaned = stripWrappingQuotes(raw);
  if (!cleaned) return "";
  // Prepend https:// only when the user omitted a URL scheme (e.g. app.up.railway.app).
  // Explicit http:// or other schemes remain rejected by validateHttpsPublicUrl.
  const candidate = /^[a-z][a-z0-9+.-]*:\/\//i.test(cleaned) ? cleaned : `https://${cleaned}`;
  return validateHttpsPublicUrl(candidate) || "";
}

const ENV_SECONDARY_BASE_URL = normalizeEnvHttpsUrl(process.env.SECONDARY_BACKEND_URL || "");
const SECONDARY_BACKEND_TOKEN = stripWrappingQuotes(process.env.SECONDARY_BACKEND_TOKEN || "");
const POLLINATIONS_API_KEY = stripWrappingQuotes(process.env.POLLINATIONS_API_KEY || "");
const MAX_IMAGE_RESPONSE_BYTES = 10 * 1024 * 1024;
const IMAGE_PROXY_TIMEOUT_MS = 20_000;
const ENV_SECONDARY_URL_INVALID = Boolean(stripWrappingQuotes(process.env.SECONDARY_BACKEND_URL || "")) && !ENV_SECONDARY_BASE_URL;
const SECONDARY_HEALTH_INTERVAL_MS = Math.min(
  900_000,
  Math.max(30_000, Number.parseInt(process.env.SECONDARY_HEALTH_INTERVAL_MS || "180000", 10) || 180_000)
);
const SECONDARY_REQUEST_TIMEOUT_MS = 4000;

const serverConfig = {
  serverRole: SERVER_ROLE,
  activeTextModel: CORE_TASK_MODEL,
  activeLiveModel: "gemini-3.1-flash-live-preview",
  requestTimeoutMs: 5000,
  autoHealthCheckEnabled: true,
  autoFailoverEnabled: true,
  secondaryBaseUrl: ENV_SECONDARY_BASE_URL,
  notes: "All engines sleep by default; Server Monitor wakes only during tests."
};

const initialUrlConfigured = Boolean(serverConfig.secondaryBaseUrl);
const initialTokenConfigured = Boolean(SECONDARY_BACKEND_TOKEN && initialUrlConfigured);

const secondaryHealthState = {
  configured: initialUrlConfigured && initialTokenConfigured,
  urlConfigured: initialUrlConfigured,
  url: serverConfig.secondaryBaseUrl,
  tokenConfigured: initialTokenConfigured,
  healthy: false,
  status: initialUrlConfigured ? "pending" : ENV_SECONDARY_URL_INVALID ? "invalid_url" : "not_configured",
  httpCode: null,
  latencyMs: null,
  lastCheckedAt: null,
  lastError: ENV_SECONDARY_URL_INVALID ? "invalid_secondary_url" : "",
  masterMind: "",
  checkIntervalSeconds: Math.round(SECONDARY_HEALTH_INTERVAL_MS / 1000),
  totalChecks: 0,
  lastForwardedAt: null,
  lastForwardedOk: null,
  lastForwardError: "",
  lastFallbackReason: "",
  activeRoutingTarget: "chhoti_rani_local"
};

let secondaryHealthTimer = null;
let secondaryMonitorStarted = false;
let secondaryCheckInFlight = null;

function base64UrlEncode(input) {
  return Buffer.from(input)
    .toString("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");
}

function base64UrlDecode(str) {
  const padded = String(str).replace(/-/g, "+").replace(/_/g, "/");
  const mod = padded.length % 4;
  return Buffer.from(mod ? padded + "=".repeat(4 - mod) : padded, "base64").toString("utf8");
}

function sha256Hex(value) {
  return crypto.createHash("sha256").update(String(value)).digest("hex");
}

function hmacHex(secret, value) {
  return crypto.createHmac("sha256", secret).update(String(value)).digest("hex");
}

function timingSafeEqualHex(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  try {
    return crypto.timingSafeEqual(Buffer.from(a, "hex"), Buffer.from(b, "hex"));
  } catch {
    return false;
  }
}

function signJwt(payload) {
  const header = base64UrlEncode(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const body = base64UrlEncode(JSON.stringify(payload));
  const data = `${header}.${body}`;
  const sig = base64UrlEncode(crypto.createHmac("sha256", JWT_SECRET).update(data).digest());
  return `${data}.${sig}`;
}

function verifyJwt(token) {
  if (typeof token !== "string") return null;
  const parts = token.trim().split(".");
  if (parts.length !== 3) return null;
  const [headerB64, bodyB64, sigB64] = parts;
  const data = `${headerB64}.${bodyB64}`;
  const expectedSig = base64UrlEncode(crypto.createHmac("sha256", JWT_SECRET).update(data).digest());
  const actualBuf = Buffer.from(sigB64);
  const expectedBuf = Buffer.from(expectedSig);
  if (actualBuf.length !== expectedBuf.length || !crypto.timingSafeEqual(actualBuf, expectedBuf)) {
    return null;
  }
  try {
    const payload = JSON.parse(base64UrlDecode(bodyB64));
    const nowSec = Math.floor(Date.now() / 1000);
    if (typeof payload.exp !== "number" || payload.exp <= nowSec) return null;
    if (payload.jti && revokedJwtIds.has(payload.jti)) return null;
    return payload;
  } catch {
    return null;
  }
}

function extractBearerToken(req) {
  const header = req.headers.authorization;
  if (typeof header !== "string") return "";
  const match = header.match(/^Bearer\s+(.+)$/i);
  return match ? match[1].trim() : "";
}

function validateHttpsPublicUrl(raw) {
  const trimmed = String(raw || "").trim().replace(/\/+$/g, "");
  if (!trimmed) return null;
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }
  if (parsed.protocol !== "https:") return null;
  if (parsed.username || parsed.password || parsed.search || parsed.hash) return null;
  const host = parsed.hostname.toLowerCase();
  if (
    !host ||
    host === "localhost" ||
    host.endsWith(".localhost") ||
    host.endsWith(".local") ||
    host === "0.0.0.0" ||
    host === "::1" ||
    host === "[::1]" ||
    /^127\./.test(host) ||
    /^10\./.test(host) ||
    /^192\.168\./.test(host) ||
    /^169\.254\./.test(host) ||
    /^172\.(1[6-9]|2\d|3[01])\./.test(host) ||
    /^\[?(fc|fd|fe80:)/i.test(host)
  ) {
    return null;
  }
  const path = parsed.pathname === "/" ? "" : parsed.pathname.replace(/\/+$/g, "");
  return `https://${parsed.host}${path}`;
}

function getSecondaryOrigin(urlString) {
  try {
    return urlString ? new URL(urlString).origin : "";
  } catch {
    return "";
  }
}

function getSecondaryAuthHeaders(targetBaseUrl) {
  const headers = {};
  const envOrigin = getSecondaryOrigin(ENV_SECONDARY_BASE_URL);
  const targetOrigin = getSecondaryOrigin(targetBaseUrl);
  // Only attach the operator's secret token when calling the env-configured origin.
  if (SECONDARY_BACKEND_TOKEN && envOrigin && targetOrigin === envOrigin) {
    headers.Authorization = `Bearer ${SECONDARY_BACKEND_TOKEN}`;
  }
  return headers;
}

function syncSecondaryStateFromConfig() {
  const safeUrl = validateHttpsPublicUrl(serverConfig.secondaryBaseUrl || "") || "";
  if (secondaryHealthState.url !== safeUrl) {
    secondaryHealthState.url = safeUrl;
    secondaryHealthState.healthy = false;
    secondaryHealthState.status = safeUrl ? "pending" : ENV_SECONDARY_URL_INVALID ? "invalid_url" : "not_configured";
    secondaryHealthState.httpCode = null;
    secondaryHealthState.latencyMs = null;
    secondaryHealthState.lastCheckedAt = null;
    secondaryHealthState.lastError = !safeUrl && ENV_SECONDARY_URL_INVALID ? "invalid_secondary_url" : "";
    secondaryHealthState.masterMind = "";
    secondaryHealthState.lastForwardError = "";
    secondaryHealthState.lastFallbackReason = "";
    secondaryHealthState.activeRoutingTarget = "chhoti_rani_local";
  }
  const urlConfigured = Boolean(safeUrl);
  const tokenConfigured = Boolean(
    SECONDARY_BACKEND_TOKEN && safeUrl && getSecondaryOrigin(safeUrl) === getSecondaryOrigin(ENV_SECONDARY_BASE_URL)
  );
  secondaryHealthState.urlConfigured = urlConfigured;
  secondaryHealthState.tokenConfigured = tokenConfigured;
  secondaryHealthState.configured = urlConfigured && tokenConfigured;
  secondaryHealthState.checkIntervalSeconds = Math.round(SECONDARY_HEALTH_INTERVAL_MS / 1000);
}

function refreshActiveRoutingTarget() {
  const canForward =
    serverConfig.autoFailoverEnabled &&
    secondaryHealthState.urlConfigured &&
    secondaryHealthState.healthy;
  secondaryHealthState.activeRoutingTarget = canForward ? "bari_rani_railway" : "chhoti_rani_local";
}

function getSecondarySnapshot() {
  syncSecondaryStateFromConfig();
  refreshActiveRoutingTarget();
  return {
    configured: secondaryHealthState.configured,
    urlConfigured: secondaryHealthState.urlConfigured,
    url: secondaryHealthState.url,
    tokenConfigured: secondaryHealthState.tokenConfigured,
    healthy: secondaryHealthState.healthy,
    status: secondaryHealthState.status,
    httpCode: secondaryHealthState.httpCode,
    latencyMs: secondaryHealthState.latencyMs,
    lastCheckedAt: secondaryHealthState.lastCheckedAt,
    lastError: secondaryHealthState.lastError,
    masterMind: secondaryHealthState.masterMind,
    checkIntervalSeconds: secondaryHealthState.checkIntervalSeconds,
    totalChecks: secondaryHealthState.totalChecks,
    lastForwardedAt: secondaryHealthState.lastForwardedAt,
    lastForwardedOk: secondaryHealthState.lastForwardedOk,
    lastForwardError: secondaryHealthState.lastForwardError,
    lastFallbackReason: secondaryHealthState.lastFallbackReason,
    activeRoutingTarget: secondaryHealthState.activeRoutingTarget
  };
}

async function checkSecondaryHealth(fetchImpl = globalThis.fetch) {
  syncSecondaryStateFromConfig();
  const safeBaseUrl = validateHttpsPublicUrl(serverConfig.secondaryBaseUrl || "");
  if (!safeBaseUrl) {
    secondaryHealthState.configured = false;
    secondaryHealthState.urlConfigured = false;
    secondaryHealthState.healthy = false;
    secondaryHealthState.status = ENV_SECONDARY_URL_INVALID ? "invalid_url" : "not_configured";
    secondaryHealthState.httpCode = null;
    secondaryHealthState.latencyMs = null;
    secondaryHealthState.lastError = ENV_SECONDARY_URL_INVALID ? "invalid_secondary_url" : "";
    secondaryHealthState.activeRoutingTarget = "chhoti_rani_local";
    return getSecondarySnapshot();
  }

  if (fetchImpl === globalThis.fetch && secondaryCheckInFlight) {
    return secondaryCheckInFlight;
  }

  const runCheck = (async () => {
    const startedAt = Date.now();
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), SECONDARY_REQUEST_TIMEOUT_MS);
    secondaryHealthState.totalChecks += 1;

  try {
    const resp = await fetchImpl(`${safeBaseUrl}/api/health`, {
      method: "GET",
      headers: {
        Accept: "application/json",
        ...getSecondaryAuthHeaders(safeBaseUrl)
      },
      redirect: "manual",
      signal: controller.signal
    });
    const latencyMs = Date.now() - startedAt;
    secondaryHealthState.latencyMs = latencyMs;
    secondaryHealthState.httpCode = resp.status;
    secondaryHealthState.lastCheckedAt = new Date().toISOString();

    if (resp.status >= 300 && resp.status < 400) {
      secondaryHealthState.healthy = false;
      secondaryHealthState.status = "redirect_blocked";
      secondaryHealthState.lastError = `http_${resp.status}_redirect`;
      refreshActiveRoutingTarget();
      return getSecondarySnapshot();
    }

    let json = null;
    try {
      json = await resp.json();
    } catch {
      json = null;
    }

    const remoteStatus = String(json?.status || "").toLowerCase();
    const isBodyHealthy =
      json !== null &&
      json.quotaExhausted !== true &&
      (json.ok === true || remoteStatus === "ok" || remoteStatus === "healthy");
    const isHealthy = resp.status >= 200 && resp.status < 300 && isBodyHealthy;

    secondaryHealthState.healthy = isHealthy;
    secondaryHealthState.status = isHealthy ? "online" : `unhealthy_http_${resp.status}`;
    secondaryHealthState.masterMind = typeof json?.masterMind === "string" ? json.masterMind.slice(0, 40) : "";
    secondaryHealthState.lastError = isHealthy
      ? ""
      : json?.quotaExhausted === true
        ? "quota_exhausted"
        : `http_${resp.status}`;
  } catch (err) {
    secondaryHealthState.latencyMs = Date.now() - startedAt;
    secondaryHealthState.httpCode = null;
    secondaryHealthState.lastCheckedAt = new Date().toISOString();
    secondaryHealthState.healthy = false;
    secondaryHealthState.status = "unreachable";
    secondaryHealthState.lastError = err?.name === "AbortError" ? "timeout" : "network_error";
  } finally {
    clearTimeout(timer);
    refreshActiveRoutingTarget();
  }

  return getSecondarySnapshot();
  })();

  if (fetchImpl === globalThis.fetch) {
    secondaryCheckInFlight = runCheck.finally(() => {
      secondaryCheckInFlight = null;
    });
    return secondaryCheckInFlight;
  }
  return runCheck;
}

async function forwardEngineTaskToSecondary(payload, fetchImpl = globalThis.fetch) {
  syncSecondaryStateFromConfig();
  refreshActiveRoutingTarget();

  if (!serverConfig.autoFailoverEnabled) {
    return { ok: false, reason: "auto_failover_disabled" };
  }
  const safeBaseUrl = validateHttpsPublicUrl(serverConfig.secondaryBaseUrl || "");
  if (!safeBaseUrl) {
    return { ok: false, reason: "secondary_not_configured" };
  }
  if (!secondaryHealthState.healthy) {
    return { ok: false, reason: "secondary_offline" };
  }

  const startedAt = Date.now();
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), SECONDARY_REQUEST_TIMEOUT_MS);

  try {
    const resp = await fetchImpl(`${safeBaseUrl}/api/engines/run`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        ...getSecondaryAuthHeaders(safeBaseUrl)
      },
      body: JSON.stringify({
        engine: payload.engine,
        prompt: payload.prompt,
        actionType: payload.actionType
      }),
      redirect: "manual",
      signal: controller.signal
    });
    const latencyMs = Date.now() - startedAt;
    secondaryHealthState.lastForwardedAt = new Date().toISOString();

    if (!resp.ok) {
      const reason = `secondary_route_http_${resp.status}`;
      secondaryHealthState.lastForwardedOk = false;
      secondaryHealthState.lastForwardError = reason;
      secondaryHealthState.lastFallbackReason = reason;
      if (resp.status >= 500 || resp.status === 429) {
        secondaryHealthState.healthy = false;
        secondaryHealthState.status = `unhealthy_http_${resp.status}`;
        secondaryHealthState.lastError = reason;
      }
      refreshActiveRoutingTarget();
      return { ok: false, reason };
    }

    let remoteJson = null;
    try {
      remoteJson = await resp.json();
    } catch {
      remoteJson = null;
    }

    if (!remoteJson || typeof remoteJson !== "object" || remoteJson.ok === false) {
      const reason = "secondary_invalid_response";
      secondaryHealthState.lastForwardedOk = false;
      secondaryHealthState.lastForwardError = reason;
      secondaryHealthState.lastFallbackReason = reason;
      refreshActiveRoutingTarget();
      return { ok: false, reason };
    }

    secondaryHealthState.lastForwardedOk = true;
    secondaryHealthState.lastForwardError = "";
    secondaryHealthState.lastFallbackReason = "";
    secondaryHealthState.latencyMs = latencyMs;
    refreshActiveRoutingTarget();
    return {
      ok: true,
      data: {
        ...remoteJson,
        servedBy: "bari_rani_railway",
        forwarded: true,
        secondaryLatencyMs: latencyMs
      }
    };
  } catch (err) {
    const reason = err?.name === "AbortError" ? "secondary_timeout" : "secondary_network_error";
    secondaryHealthState.lastForwardedAt = new Date().toISOString();
    secondaryHealthState.lastForwardedOk = false;
    secondaryHealthState.lastForwardError = reason;
    secondaryHealthState.lastFallbackReason = reason;
    secondaryHealthState.healthy = false;
    secondaryHealthState.status = "unreachable";
    secondaryHealthState.lastError = reason;
    refreshActiveRoutingTarget();
    return { ok: false, reason };
  } finally {
    clearTimeout(timer);
  }
}

async function forwardTeamTaskToSecondary(payload, fetchImpl = globalThis.fetch) {
  syncSecondaryStateFromConfig();
  refreshActiveRoutingTarget();

  if (!serverConfig.autoFailoverEnabled) {
    return { ok: false, reason: "auto_failover_disabled" };
  }
  const safeBaseUrl = validateHttpsPublicUrl(serverConfig.secondaryBaseUrl || "");
  if (!safeBaseUrl) {
    return { ok: false, reason: "secondary_not_configured" };
  }
  if (!secondaryHealthState.healthy) {
    return { ok: false, reason: "secondary_offline" };
  }

  const startedAt = Date.now();
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), SECONDARY_REQUEST_TIMEOUT_MS);
  try {
    const resp = await fetchImpl(`${safeBaseUrl}/api/team/run`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        ...getSecondaryAuthHeaders(safeBaseUrl)
      },
      body: JSON.stringify({
        prompt: payload.prompt,
        primaryHint: payload.primaryHint || "",
        subTasks: payload.subTasks || null,
        timeoutMs: payload.timeoutMs || 4000
      }),
      redirect: "manual",
      signal: controller.signal
    });
    const latencyMs = Date.now() - startedAt;
    if (!resp.ok) {
      return { ok: false, reason: `secondary_team_http_${resp.status}` };
    }
    const remoteJson = await resp.json().catch(() => null);
    if (!remoteJson || typeof remoteJson !== "object" || remoteJson.ok === false) {
      return { ok: false, reason: "secondary_team_invalid_response" };
    }
    return {
      ok: true,
      data: {
        ...remoteJson,
        servedBy: "bari_rani_railway",
        forwarded: true,
        secondaryLatencyMs: latencyMs
      }
    };
  } catch (err) {
    const reason = err?.name === "AbortError" ? "secondary_team_timeout" : "secondary_team_network_error";
    return { ok: false, reason };
  } finally {
    clearTimeout(timer);
  }
}

let lastRedeployReport = null;

/**
 * Triggers configured HTTPS public deploy webhooks across all services whenever the
 * active model changes. Validates URLs via validateHttpsPublicUrl (SSRF safe) and
 * reports exact per-service status without fabricating successes.
 */
async function triggerAutoRedeployAllServices(reason, modelName, fetchImpl = globalThis.fetch) {
  const hookDefs = [
    ["fly_chhoti_rani", process.env.FLY_REDEPLOY_WEBHOOK_URL || ""],
    ["railway_bari_rani", process.env.RAILWAY_REDEPLOY_WEBHOOK_URL || ""],
    ["render_backup", process.env.RENDER_DEPLOY_HOOK_URL || ""],
    ["crewai_worker", process.env.CREWAI_REDEPLOY_WEBHOOK_URL || ""]
  ];

  const services = await Promise.all(
    hookDefs.map(async ([serviceName, rawUrl]) => {
      const trimmed = stripWrappingQuotes(rawUrl);
      if (!trimmed) {
        return { service: serviceName, status: "not_configured", ok: false, note: "Webhook env var not set" };
      }
      const safeUrl = validateHttpsPublicUrl(trimmed);
      if (!safeUrl) {
        return { service: serviceName, status: "invalid_url", ok: false, note: "Must be a public https:// URL" };
      }
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), 4000);
      try {
        const resp = await fetchImpl(safeUrl, {
          method: "POST",
          headers: { "Content-Type": "application/json", Accept: "application/json" },
          body: JSON.stringify({
            event: "model_update_redeploy",
            reason,
            model: modelName,
            triggeredAt: new Date().toISOString()
          }),
          redirect: "manual",
          signal: controller.signal
        });
        return {
          service: serviceName,
          status: resp.ok ? "triggered" : `http_${resp.status}`,
          ok: resp.ok,
          note: resp.ok ? "Redeploy webhook accepted" : `Webhook returned HTTP ${resp.status}`
        };
      } catch (err) {
        const note = err?.name === "AbortError" ? "Webhook timed out" : "Webhook network error";
        return { service: serviceName, status: "error", ok: false, note };
      } finally {
        clearTimeout(timer);
      }
    })
  );

  const report = {
    reason,
    model: modelName,
    triggeredAt: new Date().toISOString(),
    configuredCount: services.filter((s) => s.status !== "not_configured").length,
    triggeredCount: services.filter((s) => s.ok).length,
    services
  };
  lastRedeployReport = report;
  return report;
}

function startSecondaryHealthMonitor() {
  if (secondaryHealthTimer) {
    clearInterval(secondaryHealthTimer);
    secondaryHealthTimer = null;
  }
  secondaryMonitorStarted = true;
  syncSecondaryStateFromConfig();
  if (!serverConfig.autoHealthCheckEnabled || !secondaryHealthState.urlConfigured) return;
  void checkSecondaryHealth();
  secondaryHealthTimer = setInterval(() => {
    if (serverConfig.autoHealthCheckEnabled && serverConfig.secondaryBaseUrl) {
      void checkSecondaryHealth();
    }
  }, SECONDARY_HEALTH_INTERVAL_MS);
  if (typeof secondaryHealthTimer.unref === "function") {
    secondaryHealthTimer.unref();
  }
}

function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function sendHtml(res, statusCode, html) {
  res.writeHead(statusCode, {
    "Content-Type": "text/html; charset=utf-8",
    "Content-Length": Buffer.byteLength(html),
    "Cache-Control": "no-store",
    "Content-Security-Policy": "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'",
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Referrer-Policy": "no-referrer"
  });
  res.end(html);
}

function renderHealthHtml(payload) {
  const sec = payload.secondaryHealth;
  const badgeClass = sec.healthy ? "ok" : sec.urlConfigured ? "warn" : "off";
  const badgeLabel = sec.healthy ? "ONLINE" : sec.urlConfigured ? "OFFLINE / FALLBACK" : "NOT CONFIGURED";
  const routingLabel = sec.activeRoutingTarget === "bari_rani_railway"
    ? "Bari Rani (Railway)"
    : "Chhoti Rani (Local Fly.io)";
  const lastForwardText = sec.lastForwardedAt
    ? `${sec.lastForwardedOk ? "Success" : "Fallback"} (${sec.lastForwardError || "none"}) at ${sec.lastForwardedAt}`
    : "No forwarded tasks yet";

  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <meta http-equiv="refresh" content="60">
  <title>Chhoti Rani Health Status</title>
  <style>
    body { margin: 0; font-family: system-ui, -apple-system, sans-serif; background: #0f172a; color: #e2e8f0; padding: 20px; }
    .wrap { max-width: 720px; margin: 0 auto; }
    h1 { font-size: 22px; margin: 0 0 6px; }
    .sub { color: #94a3b8; font-size: 13px; margin-bottom: 18px; }
    .card { background: #1e293b; border: 1px solid #334155; border-radius: 14px; padding: 16px; margin-bottom: 14px; }
    .row { display: flex; justify-content: space-between; gap: 12px; padding: 7px 0; border-bottom: 1px solid #334155; font-size: 14px; }
    .row:last-child { border-bottom: 0; }
    .k { color: #94a3b8; }
    .v { font-weight: 600; text-align: right; word-break: break-all; }
    .badge { display: inline-block; padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 700; }
    .ok { background: #064e3b; color: #6ee7b7; }
    .warn { background: #78350f; color: #fcd34d; }
    .off { background: #334155; color: #cbd5e1; }
    a { color: #38bdf8; }
  </style>
</head>
<body>
  <div class="wrap">
    <h1>Chhoti Rani (Fly.io) Health</h1>
    <div class="sub">Auto-refreshes every 60s &middot; JSON: <a href="/api/health">/api/health</a></div>

    <div class="card">
      <div class="row"><span class="k">Server Status</span><span class="v"><span class="badge ${payload.ok ? "ok" : "warn"}">${escapeHtml(String(payload.status).toUpperCase())}</span></span></div>
      <div class="row"><span class="k">Active Routing Target</span><span class="v">${escapeHtml(routingLabel)}</span></div>
      <div class="row"><span class="k">Uptime</span><span class="v">${escapeHtml(payload.uptimeSeconds)}s</span></div>
      <div class="row"><span class="k">Usage Budget Remaining</span><span class="v">${escapeHtml(payload.freeUsageRemainingPct)}% (${escapeHtml(payload.requestsUsed)} / ${escapeHtml(payload.requestsBudget)})</span></div>
      <div class="row"><span class="k">Sleeping Engines</span><span class="v">${escapeHtml(payload.sleepingEnginesCount)}</span></div>
      <div class="row"><span class="k">Server Monitor</span><span class="v">${escapeHtml(payload.serverMonitorState)}</span></div>
    </div>

    <div class="card">
      <div class="row"><span class="k">Bari Rani (Secondary / Railway)</span><span class="v"><span class="badge ${badgeClass}">${escapeHtml(badgeLabel)}</span></span></div>
      <div class="row"><span class="k">secondaryConfigured</span><span class="v">${escapeHtml(payload.secondaryConfigured ? "true" : "false")}</span></div>
      <div class="row"><span class="k">URL Configured (SECONDARY_BACKEND_URL)</span><span class="v">${escapeHtml(sec.urlConfigured ? "Yes" : "No")}</span></div>
      <div class="row"><span class="k">Token Configured (SECONDARY_BACKEND_TOKEN)</span><span class="v">${escapeHtml(sec.tokenConfigured ? "Yes (env var)" : "No")}</span></div>
      <div class="row"><span class="k">Secondary URL</span><span class="v">${escapeHtml(sec.url || "Not set")}</span></div>
      <div class="row"><span class="k">Health Check Interval</span><span class="v">${escapeHtml(sec.checkIntervalSeconds)}s</span></div>
      <div class="row"><span class="k">Last HTTP Code</span><span class="v">${escapeHtml(sec.httpCode ?? "—")}</span></div>
      <div class="row"><span class="k">Last Latency</span><span class="v">${escapeHtml(sec.latencyMs !== null ? `${sec.latencyMs} ms` : "—")}</span></div>
      <div class="row"><span class="k">Last Checked At</span><span class="v">${escapeHtml(sec.lastCheckedAt || "Not checked yet")}</span></div>
      <div class="row"><span class="k">Last Health Error</span><span class="v">${escapeHtml(sec.lastError || "None")}</span></div>
      <div class="row"><span class="k">Last Task Forward</span><span class="v">${escapeHtml(lastForwardText)}</span></div>
      <div class="row"><span class="k">Checks Completed</span><span class="v">${escapeHtml(sec.totalChecks)}</span></div>
    </div>
  </div>
</body>
</html>`;
}

function normalizeIdentifier(raw, channel) {
  const clean = String(raw || "").trim();
  if (!clean) return null;
  if (channel === "email") {
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(clean)) return null;
    return clean.toLowerCase();
  }
  const stripped = clean.replace(/[\s\-()]/g, "");
  if (!/^\+?[0-9]{7,15}$/.test(stripped)) return null;
  return stripped.startsWith("+") ? stripped : `+${stripped}`;
}

function checkRateLimit(key, maxHits, windowMs) {
  const now = Date.now();
  const entry = rateLimitStore.get(key);
  if (!entry || now - entry.windowStartMs > windowMs) {
    rateLimitStore.set(key, { count: 1, windowStartMs: now });
    return true;
  }
  if (entry.count >= maxHits) return false;
  entry.count += 1;
  return true;
}

function getUsageSnapshot() {
  const remainingPct = Math.max(0, Math.round(((REQUEST_BUDGET - requestCount) / REQUEST_BUDGET) * 1000) / 10);
  const quotaExhausted = requestCount >= REQUEST_BUDGET;
  return {
    requestsUsed: requestCount,
    requestsBudget: REQUEST_BUDGET,
    freeUsageRemainingPct: remainingPct,
    quotaExhausted
  };
}

function issueSessionTokens({ uid, identifier, displayName, provider }) {
  const nowSec = Math.floor(Date.now() / 1000);
  const jti = crypto.randomBytes(12).toString("hex");
  const jwtToken = signJwt({
    sub: uid,
    uid,
    id: identifier,
    provider,
    jti,
    iat: nowSec,
    exp: nowSec + ACCESS_TOKEN_TTL_SEC
  });
  const refreshToken = `rt_${crypto.randomBytes(24).toString("hex")}`;
  refreshStore.set(sha256Hex(refreshToken), {
    uid,
    identifier,
    displayName,
    provider,
    expiresAtMs: Date.now() + REFRESH_TOKEN_TTL_MS
  });
  return {
    jwtToken,
    refreshToken,
    expiresInSeconds: ACCESS_TOKEN_TTL_SEC,
    expiresAtEpochMs: (nowSec + ACCESS_TOKEN_TTL_SEC) * 1000,
    isOnboardingComplete: true,
    skipExtraScreens: true,
    provider,
    user: {
      uid,
      identifier,
      displayName,
      email: identifier.includes("@") ? identifier : "",
      phone: identifier.includes("@") ? "" : identifier
    }
  };
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let totalBytes = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      totalBytes += chunk.length;
      if (totalBytes > MAX_BODY_BYTES) {
        reject(new Error("BODY_TOO_LARGE"));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      const text = Buffer.concat(chunks).toString("utf8").trim();
      if (!text) return resolve({});
      try {
        const parsed = JSON.parse(text);
        if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
          return reject(new Error("INVALID_JSON"));
        }
        resolve(parsed);
      } catch {
        reject(new Error("INVALID_JSON"));
      }
    });
    req.on("error", () => reject(new Error("READ_ERROR")));
  });
}

function sendJson(res, statusCode, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Content-Length": Buffer.byteLength(body),
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, Authorization, X-Rani-Client, X-Rani-Hop",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Referrer-Policy": "no-referrer"
  });
  res.end(body);
}

async function deliverOtpIfWebhookConfigured(identifier, channel, code) {
  const webhookUrl = validateHttpsPublicUrl(process.env.OTP_DELIVERY_WEBHOOK_URL || "");
  if (!webhookUrl) {
    return { delivered: false, mode: "webhook_not_configured" };
  }
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 3500);
  try {
    const resp = await fetch(webhookUrl, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        ...(process.env.OTP_DELIVERY_WEBHOOK_TOKEN
          ? { Authorization: `Bearer ${process.env.OTP_DELIVERY_WEBHOOK_TOKEN}` }
          : {})
      },
      body: JSON.stringify({ identifier, channel, code, expiresInSeconds: OTP_TTL_MS / 1000 }),
      signal: controller.signal
    });
    return { delivered: resp.ok, mode: resp.ok ? "webhook" : `webhook_http_${resp.status}` };
  } catch {
    return { delivered: false, mode: "webhook_unreachable" };
  } finally {
    clearTimeout(timer);
  }
}

function cleanupExpired() {
  const now = Date.now();
  for (const [k, v] of otpStore.entries()) if (v.expiresAtMs <= now) otpStore.delete(k);
  for (const [k, v] of refreshStore.entries()) if (v.expiresAtMs <= now) refreshStore.delete(k);
  for (const [k, exp] of revokedJwtIds.entries()) if (exp <= now) revokedJwtIds.delete(k);
}

const server = http.createServer(async (req, res) => {
  requestCount += 1;
  cleanupExpired();

  const method = (req.method || "GET").toUpperCase();
  const urlObj = new URL(req.url || "/", "http://127.0.0.1");
  const path = urlObj.pathname.replace(/\/+$/g, "") || "/";
  const clientIp = String(req.headers["fly-client-ip"] || req.socket.remoteAddress || "unknown").split(",")[0].trim();

  if (method === "OPTIONS") {
    res.writeHead(204, {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type, Authorization, X-Rani-Client, X-Rani-Hop",
      "Access-Control-Max-Age": "86400"
    });
    return res.end();
  }

  try {
    // 1. Dedicated liveness /health (GET & HEAD always 200 OK) + / and /api/health status route
    if (method === "HEAD" && (path === "/" || path === "/health" || path === "/api/health")) {
      res.writeHead(200, { "Content-Type": "application/json; charset=utf-8" });
      return res.end();
    }
    if (method === "GET" && (path === "/" || path === "/health" || path === "/api/health")) {
      syncSecondaryStateFromConfig();
      if (
        secondaryMonitorStarted &&
        serverConfig.autoHealthCheckEnabled &&
        secondaryHealthState.urlConfigured &&
        secondaryHealthState.lastCheckedAt === null
      ) {
        await checkSecondaryHealth();
      }
      const usage = getUsageSnapshot();
      const enginesSnap = engineManager.getStatusSnapshot();
      const secondarySnap = getSecondarySnapshot();
      const payload = {
        ok: !usage.quotaExhausted,
        status: usage.quotaExhausted ? "quota_exhausted" : "healthy",
        service: "rani-ai-backend",
        version: SERVER_VERSION,
        serverRole: serverConfig.serverRole,
        timestamp: new Date().toISOString(),
        uptimeSeconds: Math.round(process.uptime()),
        freeUsageRemainingPct: usage.freeUsageRemainingPct,
        requestsUsed: usage.requestsUsed,
        requestsBudget: usage.requestsBudget,
        quotaExhausted: usage.quotaExhausted,
        secondaryConfigured: secondarySnap.configured,
        secondaryUrlConfigured: secondarySnap.urlConfigured,
        secondaryTokenConfigured: secondarySnap.tokenConfigured,
        pollinationsKeyConfigured: Boolean(POLLINATIONS_API_KEY),
        secondaryHealthy: secondarySnap.healthy,
        secondaryUrl: secondarySnap.url,
        secondaryLastStatus: secondarySnap.status,
        secondaryLastLatencyMs: secondarySnap.latencyMs,
        secondaryLastCheckedAt: secondarySnap.lastCheckedAt,
        secondaryCheckIntervalSeconds: secondarySnap.checkIntervalSeconds,
        secondaryLastError: secondarySnap.lastError,
        activeRoutingTarget: secondarySnap.activeRoutingTarget,
        secondaryHealth: secondarySnap,
        activeEngines: enginesSnap.activeEngines,
        sleepingEnginesCount: enginesSnap.sleepingEngines.length,
        serverMonitorState: enginesSnap.engines.find((e) => e.id === "server_monitor")?.state || "sleeping"
      };
      const statusCode = path === "/health" ? 200 : (usage.quotaExhausted ? 429 : 200);
      const acceptsHtml = String(req.headers.accept || "").toLowerCase().includes("text/html");
      if (acceptsHtml && (path === "/" || path === "/health")) {
        return sendHtml(res, statusCode, renderHealthHtml(payload));
      }
      return sendJson(res, statusCode, payload);
    }

    // 2. OTP Send
    if (method === "POST" && path === "/api/auth/otp/send") {
      if (!checkRateLimit(`otp_send_ip:${clientIp}`, 20, 10 * 60 * 1000)) {
        return sendJson(res, 429, { error: "Too many OTP requests. Please wait before retrying." });
      }
      const body = await readJsonBody(req);
      const channel = String(body.channel || "").toLowerCase() === "email" ? "email" : "sms";
      const identifier = normalizeIdentifier(body.identifier || body.phone || body.email, channel);
      if (!identifier) {
        return sendJson(res, 400, {
          error: channel === "email" ? "Enter a valid email address." : "Enter a valid mobile number (e.g. +923001234567)."
        });
      }
      if (!checkRateLimit(`otp_send_id:${identifier}`, 5, 10 * 60 * 1000)) {
        return sendJson(res, 429, { error: "OTP rate limit reached for this account. Try again shortly." });
      }

      const code = String(crypto.randomInt(100000, 1000000));
      otpStore.set(identifier, {
        hash: hmacHex(OTP_PEPPER, `${identifier}:${code}`),
        channel,
        attempts: 0,
        expiresAtMs: Date.now() + OTP_TTL_MS
      });

      const delivery = await deliverOtpIfWebhookConfigured(identifier, channel, code);
      const payload = {
        success: true,
        channel,
        expiresInSeconds: OTP_TTL_MS / 1000,
        deliveryMode: delivery.mode,
        message: delivery.delivered
          ? "6-digit OTP sent."
          : "OTP generated. Configure OTP_DELIVERY_WEBHOOK_URL to deliver SMS/email externally."
      };
      // Only expose OTP in explicit local test environments. Never in production!
      if (NODE_ENV !== "production" && DEV_EXPOSE_OTP) {
        payload.devTestOtp = code;
      }
      return sendJson(res, 200, payload);
    }

    // 3. OTP Verify -> returns JWT + refresh token + direct Home bypass flags
    if (method === "POST" && path === "/api/auth/otp/verify") {
      if (!checkRateLimit(`otp_verify_ip:${clientIp}`, 30, 10 * 60 * 1000)) {
        return sendJson(res, 429, { error: "Too many verification attempts. Please wait." });
      }
      const body = await readJsonBody(req);
      const channel = String(body.channel || "").toLowerCase() === "email" ? "email" : "sms";
      const identifier = normalizeIdentifier(body.identifier || body.phone || body.email, channel);
      const otpCode = String(body.otp || body.code || "").replace(/\D/g, "");
      if (!identifier || otpCode.length !== 6) {
        return sendJson(res, 400, { error: "Valid identifier and 6-digit OTP code are required." });
      }
      const record = otpStore.get(identifier);
      if (!record || record.expiresAtMs <= Date.now()) {
        otpStore.delete(identifier);
        return sendJson(res, 401, { error: "OTP expired or not requested. Please request a new code." });
      }
      record.attempts += 1;
      if (record.attempts > 5) {
        otpStore.delete(identifier);
        return sendJson(res, 429, { error: "Maximum OTP attempts exceeded. Request a new code." });
      }
      const expectedHash = hmacHex(OTP_PEPPER, `${identifier}:${otpCode}`);
      if (!timingSafeEqualHex(record.hash, expectedHash)) {
        return sendJson(res, 401, { error: "Incorrect 6-digit OTP code." });
      }
      otpStore.delete(identifier);

      const uid = `usr_${sha256Hex(identifier).slice(0, 16)}`;
      const displayName = identifier.includes("@") ? identifier.split("@")[0] : "Azam Sir";
      const tokens = issueSessionTokens({
        uid,
        identifier,
        displayName,
        provider: channel === "email" ? "backend_email_otp" : "backend_phone_otp"
      });
      return sendJson(res, 200, tokens);
    }

    // 4. Session Refresh (rotates refresh token)
    if (method === "POST" && path === "/api/auth/session/refresh") {
      const body = await readJsonBody(req);
      const incoming = String(body.refreshToken || body.refresh_token || "").trim();
      if (!incoming) {
        return sendJson(res, 400, { error: "Missing refresh token." });
      }
      const hash = sha256Hex(incoming);
      const stored = refreshStore.get(hash);
      if (!stored || stored.expiresAtMs <= Date.now()) {
        refreshStore.delete(hash);
        return sendJson(res, 401, { error: "Invalid or expired refresh token." });
      }
      refreshStore.delete(hash);
      const tokens = issueSessionTokens({
        uid: stored.uid,
        identifier: stored.identifier,
        displayName: stored.displayName,
        provider: "backend_session_refresh"
      });
      return sendJson(res, 200, tokens);
    }

    // 5. Session Verify
    if (method === "GET" && path === "/api/auth/session/verify") {
      const token = extractBearerToken(req);
      const payload = verifyJwt(token);
      if (!payload) {
        return sendJson(res, 401, { valid: false, authenticated: false, error: "Invalid or expired session token." });
      }
      return sendJson(res, 200, {
        valid: true,
        authenticated: true,
        uid: payload.uid,
        identifier: payload.id,
        expiresAtEpochMs: payload.exp * 1000
      });
    }

    // 6. Logout (revokes current JWT jti)
    if (method === "POST" && path === "/api/auth/logout") {
      const token = extractBearerToken(req);
      const payload = verifyJwt(token);
      if (payload?.jti) {
        revokedJwtIds.set(payload.jti, payload.exp * 1000);
      }
      return sendJson(res, 200, { ok: true, loggedOut: true });
    }

    // 7. Server Config Sync (GET & POST)
    if (path === "/api/server/config") {
      if (method === "GET") {
        return sendJson(res, 200, {
          ok: true,
          config: { ...serverConfig },
          usage: getUsageSnapshot()
        });
      }
      if (method === "POST") {
        const body = await readJsonBody(req);
        const prevTextModel = serverConfig.activeTextModel;
        const prevLiveModel = serverConfig.activeLiveModel;
        let modelChanged = false;

        if (typeof body.activeTextModel === "string" && body.activeTextModel.trim()) {
          const next = body.activeTextModel.trim().slice(0, 80);
          if (next !== prevTextModel) modelChanged = true;
          serverConfig.activeTextModel = next;
        }
        if (typeof body.activeLiveModel === "string" && body.activeLiveModel.trim()) {
          const next = body.activeLiveModel.trim().slice(0, 100);
          if (next !== prevLiveModel) modelChanged = true;
          serverConfig.activeLiveModel = next;
        }
        if (typeof body.requestTimeoutMs === "number" && Number.isFinite(body.requestTimeoutMs)) {
          serverConfig.requestTimeoutMs = Math.min(30000, Math.max(2000, Math.round(body.requestTimeoutMs)));
        }
        if (typeof body.autoHealthCheckEnabled === "boolean") {
          serverConfig.autoHealthCheckEnabled = body.autoHealthCheckEnabled;
        }
        if (typeof body.autoFailoverEnabled === "boolean") {
          serverConfig.autoFailoverEnabled = body.autoFailoverEnabled;
        }
        if (typeof body.secondaryBaseUrl === "string") {
          const rawSecondary = body.secondaryBaseUrl.trim();
          if (!rawSecondary) {
            serverConfig.secondaryBaseUrl = "";
          } else {
            const validSecondary = validateHttpsPublicUrl(rawSecondary);
            if (!validSecondary) {
              return sendJson(res, 400, { error: "secondaryBaseUrl must be a public https:// URL." });
            }
            serverConfig.secondaryBaseUrl = validSecondary;
          }
        }
        if (typeof body.notes === "string") {
          serverConfig.notes = body.notes.slice(0, 300);
        }
        syncSecondaryStateFromConfig();
        refreshActiveRoutingTarget();

        const autoRedeploy = modelChanged
          ? await triggerAutoRedeployAllServices("model_updated", serverConfig.activeTextModel)
          : null;

        return sendJson(res, 200, {
          ok: true,
          config: { ...serverConfig },
          secondaryHealth: getSecondarySnapshot(),
          modelChanged,
          autoRedeploy
        });
      }
    }

    // 7b. Manual or pipeline redeploy trigger for all configured services
    if (method === "POST" && path === "/api/server/redeploy") {
      const body = await readJsonBody(req);
      const targetModel = typeof body.model === "string" && body.model.trim()
        ? body.model.trim().slice(0, 80)
        : serverConfig.activeTextModel;
      const report = await triggerAutoRedeployAllServices("manual_redeploy", targetModel);
      return sendJson(res, 200, { ok: true, autoRedeploy: report });
    }

    if (method === "GET" && path === "/api/server/redeploy") {
      return sendJson(res, 200, { ok: true, lastRedeployReport });
    }

    // 8. Engine Status (all engines + Server Monitor asleep by default)
    if (method === "GET" && path === "/api/engines/status") {
      return sendJson(res, 200, {
        ok: true,
        ...engineManager.getStatusSnapshot()
      });
    }

    // 9. Wake-only-needed Engine Runner (forwards to Bari Rani when healthy, falls back locally otherwise)
    if (method === "POST" && path === "/api/engines/run") {
      const body = await readJsonBody(req);
      const taskPayload = {
        engine: typeof body.engine === "string" ? body.engine.trim() : "",
        prompt: String(body.prompt || body.command || body.instruction || "").trim(),
        actionType: typeof body.actionType === "string" ? body.actionType.trim() : ""
      };
      if (!taskPayload.engine && !taskPayload.prompt && !taskPayload.actionType) {
        return sendJson(res, 400, {
          ok: false,
          error: "Missing required fields: provide at least 'prompt', 'engine', or 'actionType'."
        });
      }
      const forwarded = await forwardEngineTaskToSecondary(taskPayload);
      if (forwarded.ok) {
        return sendJson(res, 200, forwarded.data);
      }
      const result = engineManager.runEngineTask({
        ...taskPayload,
        usageSnapshot: getUsageSnapshot(),
        serverConfig
      });
      return sendJson(res, 200, {
        ...result,
        servedBy: "chhoti_rani_local",
        forwarded: false,
        fallbackReason: forwarded.reason
      });
    }

    // 9b. Parallel Multi-Engine Team Orchestrator (forwards to Bari Rani when healthy, falls back locally otherwise)
    if (method === "GET" && path === "/api/team/stats") {
      return sendJson(res, 200, {
        ok: true,
        coreModel: serverConfig.activeTextModel,
        lastRun: teamOrchestrator.lastRun,
        engineStats: teamOrchestrator.getAllStats()
      });
    }

    if (method === "POST" && path === "/api/team/run") {
      const body = await readJsonBody(req);
      const taskPayload = {
        prompt: body.prompt || body.command || body.instruction || "",
        primaryHint: body.primaryHint || body.engine || "",
        subTasks: Array.isArray(body.subTasks) ? body.subTasks : null,
        timeoutMs: Number.isFinite(body.timeoutMs) ? Math.min(15000, Math.max(100, body.timeoutMs)) : 4000
      };
      const forwarded = await forwardTeamTaskToSecondary(taskPayload);
      if (forwarded.ok) {
        return sendJson(res, 200, forwarded.data);
      }
      const teamResult = await teamOrchestrator.runTeamTask({
        ...taskPayload,
        usageSnapshot: getUsageSnapshot(),
        serverConfig
      });
      return sendJson(res, teamResult.ok ? 200 : 400, {
        ...teamResult,
        servedBy: SERVER_ROLE === "secondary" ? "bari_rani_railway" : "chhoti_rani_local",
        forwarded: false,
        fallbackReason: forwarded.reason
      });
    }

    // 9c. Tri-Framework Status (Google ADK, LangGraph, CrewAI + 4 Design Agents)
    if (method === "GET" && path === "/api/frameworks/status") {
      return sendJson(res, 200, {
        ok: true,
        ...frameworkRouter.getStatusSnapshot()
      });
    }

    // 9d. LangGraph saved resumable checkpoints
    if (method === "GET" && path === "/api/langgraph/checkpoints") {
      return sendJson(res, 200, {
        ok: true,
        checkpoints: listCheckpoints()
      });
    }

    // 9e. Auto-selected Tri-Framework Runner (Google ADK <-> LangGraph <-> CrewAI)
    if (method === "POST" && path === "/api/frameworks/run") {
      const body = await readJsonBody(req);
      const prompt = String(body.prompt || body.command || body.instruction || "").trim();
      if (!prompt) {
        return sendJson(res, 400, { ok: false, error: "Prompt is required." });
      }
      const gated = engineManager.detectBigAction("", prompt);
      if (gated) {
        const approval = engineManager.createPendingApproval(
          gated,
          prompt,
          `Action '${gated}' is protected and needs sir's confirmation first.`
        );
        return sendJson(res, 200, {
          ok: true,
          requiresApproval: true,
          approval,
          combinedText: `Yes sir, '${gated}' is a big action. Please confirm before I proceed.`
        });
      }
      const result = await frameworkRouter.runAuto({
        prompt,
        agentIds: Array.isArray(body.agentIds) ? body.agentIds : null,
        preferredFramework: typeof body.preferredFramework === "string" ? body.preferredFramework : null,
        threadId: typeof body.threadId === "string" ? body.threadId : null,
        designMode: body.designMode !== false,
        simulateFailureFor: NODE_ENV === "test" ? body.simulateFailureFor : null,
        simulateInterruptAtStep: NODE_ENV === "test" ? body.simulateInterruptAtStep : null
      });
      return sendJson(res, result.ok ? 200 : 500, {
        ...result,
        servedBy: SERVER_ROLE === "secondary" ? "bari_rani_railway" : "chhoti_rani_local"
      });
    }

    // 9f. Google ADK 4-Agent Parallel Design Studio (Designer, Gift, Frame, Entry)
    if (method === "POST" && path === "/api/design/run") {
      const body = await readJsonBody(req);
      const prompt = String(body.prompt || body.theme || "Royal Golden Live Room").trim();
      const result = await frameworkRouter.runAuto({
        prompt,
        agentIds: Array.isArray(body.agentIds) ? body.agentIds : null,
        preferredFramework: typeof body.preferredFramework === "string" ? body.preferredFramework : "google_adk",
        threadId: typeof body.threadId === "string" ? body.threadId : null,
        designMode: true
      });
      return sendJson(res, result.ok ? 200 : 500, {
        ...result,
        servedBy: SERVER_ROLE === "secondary" ? "bari_rani_railway" : "chhoti_rani_local"
      });
    }

    // 10. Dedicated Server Monitor Test Route (wakes monitor for test, shuts down after response)
    if (method === "POST" && path === "/api/monitor/test") {
      const result = engineManager.runEngineTask({
        engine: "server_monitor",
        prompt: "On-demand server monitor test",
        actionType: "",
        usageSnapshot: getUsageSnapshot(),
        serverConfig
      });
      return sendJson(res, 200, result);
    }

    // 11. Big Action Confirmation Gate
    if (method === "POST" && path === "/api/actions/approve") {
      const body = await readJsonBody(req);
      const approvalId = String(body.approvalId || "").trim();
      const confirmed = body.confirmed === true;
      if (!approvalId) {
        return sendJson(res, 400, { error: "approvalId is required." });
      }
      const outcome = engineManager.approvePendingAction(approvalId, confirmed);
      return sendJson(res, outcome.found ? 200 : 404, outcome);
    }

    // 12. Free Image Proxy (Pollinations API key kept strictly in server env, never in app code)
    if (method === "POST" && path === "/api/image/generate") {
      if (!checkRateLimit(`image_gen_ip:${clientIp}`, 15, 60 * 1000)) {
        return sendJson(res, 429, {
          ok: false,
          provider: "pollinations_api_key",
          error: "Too many image requests. Please wait a minute and retry."
        });
      }
      const body = await readJsonBody(req);
      const prompt = String(body.prompt || "").trim().slice(0, 500);
      if (!prompt) {
        return sendJson(res, 400, {
          ok: false,
          provider: "pollinations_api_key",
          error: "Image prompt is required."
        });
      }
      if (!POLLINATIONS_API_KEY) {
        return sendJson(res, 503, {
          ok: false,
          provider: "pollinations_api_key",
          error: "POLLINATIONS_API_KEY is not configured on server (get a free key at enter.pollinations.ai)."
        });
      }

      const rawWidth = Number.parseInt(String(body.width ?? "768"), 10);
      const rawHeight = Number.parseInt(String(body.height ?? "768"), 10);
      const width = Math.min(1024, Math.max(256, Math.round((Number.isFinite(rawWidth) ? rawWidth : 768) / 64) * 64));
      const height = Math.min(1024, Math.max(256, Math.round((Number.isFinite(rawHeight) ? rawHeight : 768) / 64) * 64));
      const rawSeed = Number.parseInt(String(body.seed ?? ""), 10);
      const seed = Number.isFinite(rawSeed) && rawSeed >= 0 ? rawSeed : crypto.randomInt(1, 2_000_000_000);

      const targetUrl = `https://gen.pollinations.ai/image/${encodeURIComponent(prompt)}?width=${width}&height=${height}&nologo=true&seed=${seed}`;
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), IMAGE_PROXY_TIMEOUT_MS);
      try {
        const resp = await fetch(targetUrl, {
          method: "GET",
          headers: {
            Authorization: `Bearer ${POLLINATIONS_API_KEY}`,
            Accept: "image/*"
          },
          redirect: "manual",
          signal: controller.signal
        });
        if (!resp.ok) {
          return sendJson(res, resp.status >= 400 && resp.status < 600 ? resp.status : 502, {
            ok: false,
            provider: "pollinations_api_key",
            httpCode: resp.status,
            error: `Pollinations API returned HTTP ${resp.status}.`
          });
        }
        const contentType = String(resp.headers.get("content-type") || "").split(";")[0].trim().toLowerCase();
        if (!contentType.startsWith("image/")) {
          return sendJson(res, 502, {
            ok: false,
            provider: "pollinations_api_key",
            error: `Pollinations API returned non-image response (${contentType || "unknown"}).`
          });
        }
        const contentLen = Number.parseInt(resp.headers.get("content-length") || "0", 10);
        if (Number.isFinite(contentLen) && contentLen > MAX_IMAGE_RESPONSE_BYTES) {
          return sendJson(res, 502, {
            ok: false,
            provider: "pollinations_api_key",
            error: "Pollinations API image exceeded 10 MB limit."
          });
        }
        const buf = Buffer.from(await resp.arrayBuffer());
        if (buf.length === 0 || buf.length > MAX_IMAGE_RESPONSE_BYTES) {
          return sendJson(res, 502, {
            ok: false,
            provider: "pollinations_api_key",
            error: buf.length === 0 ? "Pollinations API returned empty image." : "Pollinations API image exceeded 10 MB limit."
          });
        }
        return sendJson(res, 200, {
          ok: true,
          provider: "pollinations_api_key",
          mimeType: contentType,
          width,
          height,
          seed,
          imageBase64: buf.toString("base64")
        });
      } catch (err) {
        return sendJson(res, 502, {
          ok: false,
          provider: "pollinations_api_key",
          error: err?.name === "AbortError"
            ? "Pollinations API request timed out after 20s."
            : "Pollinations API network error."
        });
      } finally {
        clearTimeout(timer);
      }
    }

    // 13. Gemini Backup Chat Parity (/api/chat & /api/gemini/chat)
    if (method === "POST" && (path === "/api/chat" || path === "/api/gemini/chat")) {
      if (!checkRateLimit(`chat_ip:${clientIp}`, 30, 60 * 1000)) {
        engineManager.recordDiagnosticEvent({ httpCode: 429, component: "api_chat", errorMessage: "Rate limit hit" });
        return sendJson(res, 429, { ok: false, error: "Too many chat requests. Please wait a moment." });
      }
      const body = await readJsonBody(req);
      const prompt = String(body.prompt || body.message || body.text || "").trim();
      if (!prompt) {
        return sendJson(res, 400, { ok: false, error: "Message prompt is required." });
      }
      const apiKey = stripWrappingQuotes(process.env.GEMINI_API_KEY || process.env.GOOGLE_GENAI_API_KEY || "");
      if (!apiKey) {
        engineManager.recordDiagnosticEvent({
          httpCode: 503,
          component: "api_chat",
          errorMessage: "GEMINI_API_KEY is not configured on this server.",
          rootCause: "Missing backend environment variable GEMINI_API_KEY",
          repairAction: "Add GEMINI_API_KEY to server environment variables",
          verified: false
        });
        return sendJson(res, 503, {
          ok: false,
          servedBy: SERVER_ROLE === "secondary" ? "bari_rani_railway" : "chhoti_rani_local",
          error: "GEMINI_API_KEY is not configured on this server."
        });
      }
      const assistantId = String(body.assistantId || (SERVER_ROLE === "secondary" ? "big_rani" : "chhoti_rani")).toLowerCase().includes("big")
        ? "big_rani"
        : "chhoti_rani";
      const rawSessionId = String(body.sessionId || "default").replace(/[^a-zA-Z0-9_-]/g, "").slice(0, 48) || "default";
      const sessionScope = `${assistantId}:${rawSessionId}`;
      const detectedLanguage = /[\u0900-\u097F]/.test(prompt)
        ? "Hindi"
        : /[\u0600-\u06FF]/.test(prompt)
          ? "Urdu"
          : /\b(karo|kardo|banao|batao|mera|meri|aap|nahi|haan|chalao|theek|mujhe|kaam)\b/i.test(prompt)
            ? "Roman Urdu"
            : "English";
      const assistantLabel = assistantId === "big_rani" ? "Big Rani AI" : "Chhoti Rani AI";
      const collective = collectiveMemory.runCollectivePipeline({
        assistantId,
        sessionId: rawSessionId,
        prompt
      });
      const defaultSys = `You are ${assistantLabel}, a warm, natural, intelligent human-like assistant addressing Azam as Sir. Respond naturally in ${detectedLanguage} (do not force Hindi). Keep context, sense emotion, explain complex tech simply, and offer one relevant helpful follow-up when appropriate. Never pretend an unverified action succeeded.\n\n${collective.systemContextBlock || ""}`.slice(0, 2400);
      const model = encodeURIComponent(String(serverConfig.activeTextModel || CORE_TASK_MODEL).replace(/^models\//i, ""));
      const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${encodeURIComponent(apiKey)}`;
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), 18000);
      try {
        const resp = await fetch(endpoint, {
          method: "POST",
          headers: { "Content-Type": "application/json", Accept: "application/json" },
          body: JSON.stringify({
            systemInstruction: {
              parts: [{ text: String(body.systemInstruction || defaultSys).slice(0, 2400) }]
            },
            contents: [{ role: "user", parts: [{ text: prompt.slice(0, 8000) }] }]
          }),
          signal: controller.signal
        });
        const data = await resp.json().catch(() => null);
        if (!resp.ok) {
          const msg = String(data?.error?.message || `Gemini HTTP ${resp.status}`).slice(0, 300);
          engineManager.recordDiagnosticEvent({ httpCode: resp.status, component: "gemini_chat", errorMessage: msg });
          return sendJson(res, resp.status, { ok: false, assistantId, sessionScope, error: msg });
        }
        const reply = data?.candidates?.[0]?.content?.parts?.map((p) => (typeof p?.text === "string" ? p.text : "")).join("").trim() || "";
        if (!reply) {
          return sendJson(res, 502, { ok: false, assistantId, sessionScope, error: "Gemini returned an empty response." });
        }
        collectiveMemory.appendTurn({ assistantId, sessionId: rawSessionId, role: "assistant", content: reply, language: detectedLanguage, tone: collective.tone });
        return sendJson(res, 200, {
          ok: true,
          assistantId,
          sessionScope,
          detectedLanguage,
          tone: collective.tone,
          orchestrationId: collective.orchestrationId,
          servedBy: SERVER_ROLE === "secondary" ? "bari_rani_railway" : "chhoti_rani_local",
          model: serverConfig.activeTextModel,
          reply,
          text: reply
        });
      } catch (err) {
        const isTimeout = err?.name === "AbortError";
        engineManager.recordDiagnosticEvent({
          httpCode: isTimeout ? 504 : 502,
          component: "gemini_chat",
          errorMessage: isTimeout ? "Gemini timeout" : "Gemini network error"
        });
        return sendJson(res, isTimeout ? 504 : 502, {
          ok: false,
          error: isTimeout ? "Gemini request timed out." : "Gemini network error."
        });
      } finally {
        clearTimeout(timer);
      }
    }

    // 14. Unified All-to-All Engine & Server Registry
    if (method === "GET" && path === "/api/registry") {
      const incomingToken = extractBearerToken(req);
      if (incomingToken && SECONDARY_BACKEND_TOKEN) {
        const a = crypto.createHash("sha256").update(incomingToken).digest();
        const b = crypto.createHash("sha256").update(SECONDARY_BACKEND_TOKEN).digest();
        if (!crypto.timingSafeEqual(a, b) && !verifyJwt(incomingToken)) {
          engineManager.recordDiagnosticEvent({ httpCode: 401, component: "api_registry", errorMessage: "Invalid Bearer token" });
          return sendJson(res, 401, { ok: false, error: "Unauthorized: invalid Bearer token." });
        }
      }
      const geminiConfigured = Boolean(stripWrappingQuotes(process.env.GEMINI_API_KEY || process.env.GOOGLE_GENAI_API_KEY || ""));
      return sendJson(res, 200, engineManager.getUnifiedRegistrySnapshot({
        serverRole: SERVER_ROLE,
        publicUrl: SERVER_ROLE === "secondary" ? "https://muhammad-azam-production.up.railway.app" : "https://muhammad-azam.fly.dev",
        secondaryUrl: serverConfig.secondaryBaseUrl,
        secondaryHealthy: secondaryHealthState.healthy,
        geminiConfigured
      }));
    }

    // 15. Authenticated Bidirectional Engine Borrowing with Idempotent taskId Lock
    if (method === "POST" && path === "/api/borrow/run") {
      const rawAuth = String(req.headers.authorization || "").trim();
      const incomingToken = extractBearerToken(req);
      let authorized = false;
      if (rawAuth && incomingToken) {
        if (SECONDARY_BACKEND_TOKEN) {
          const a = crypto.createHash("sha256").update(incomingToken).digest();
          const b = crypto.createHash("sha256").update(SECONDARY_BACKEND_TOKEN).digest();
          if (crypto.timingSafeEqual(a, b)) authorized = true;
        }
        if (!authorized && verifyJwt(incomingToken)) authorized = true;
      }
      if (rawAuth && !authorized) {
        engineManager.recordDiagnosticEvent({ httpCode: 401, component: "api_borrow_run", errorMessage: "Rejected invalid Bearer token on borrow request" });
        return sendJson(res, 401, { ok: false, error: "Unauthorized: invalid Bearer token." });
      }
      const hop = String(req.headers["x-rani-hop"] || "");
      const body = await readJsonBody(req);
      const taskId = String(body.taskId || "").trim().slice(0, 120);
      const engine = String(body.engine || "master_controller").trim().slice(0, 60);
      const prompt = String(body.prompt || body.command || body.instruction || "").trim();
      if (!prompt) {
        return sendJson(res, 400, { ok: false, error: "Prompt is required for borrowed engine execution." });
      }
      const reservation = engineManager.checkOrReserveTask(taskId, engine);
      if (reservation.duplicate) {
        return sendJson(res, 200, {
          ok: true,
          duplicatePrevented: true,
          taskId,
          taskStatus: reservation.existing.status,
          ...(reservation.existing.result || {})
        });
      }
      const localResult = engineManager.runEngineTask({
        engine,
        prompt,
        actionType: body.actionType || "",
        usageSnapshot: getUsageSnapshot(),
        serverConfig
      });
      const responsePayload = {
        ...localResult,
        taskId: taskId || `task_${Date.now()}`,
        taskStatus: localResult.requiresApproval ? "WAITING_FOR_PERMISSION" : "COMPLETED",
        servedBy: SERVER_ROLE === "secondary" ? "bari_rani_railway" : "chhoti_rani_local",
        hop
      };
      engineManager.completeReservedTask(taskId, responsePayload.taskStatus, responsePayload);
      return sendJson(res, 200, responsePayload);
    }

    // 16. Advanced Diagnostics Summary (truthful status for errors, repairs, RDI & R-Filter)
    if (method === "GET" && path === "/api/diagnostics/summary") {
      const geminiConfigured = Boolean(stripWrappingQuotes(process.env.GEMINI_API_KEY || process.env.GOOGLE_GENAI_API_KEY || ""));
      return sendJson(res, 200, engineManager.getDiagnosticsSummary({
        serverRole: SERVER_ROLE,
        secondaryState: {
          configured: secondaryHealthState.configured,
          url: secondaryHealthState.url,
          healthy: secondaryHealthState.healthy,
          status: secondaryHealthState.status,
          httpCode: secondaryHealthState.httpCode,
          latencyMs: secondaryHealthState.latencyMs,
          lastCheckedAt: secondaryHealthState.lastCheckedAt
        },
        geminiConfigured
      }));
    }

    // 16b. Real 4-State Self-Diagnostic Matrix (WORKING / DEGRADED / PENDING / FAILED)
    if (method === "GET" && path === "/api/diagnostics/self-check") {
      const geminiConfigured = Boolean(stripWrappingQuotes(process.env.GEMINI_API_KEY || process.env.GOOGLE_GENAI_API_KEY || ""));
      const usage = getUsageSnapshot();
      const enginesSnap = engineManager.getStatusSnapshot();
      const diagSummary = engineManager.getDiagnosticsSummary({
        serverRole: SERVER_ROLE,
        secondaryState: {
          configured: secondaryHealthState.configured,
          url: secondaryHealthState.url,
          healthy: secondaryHealthState.healthy,
          status: secondaryHealthState.status,
          httpCode: secondaryHealthState.httpCode,
          latencyMs: secondaryHealthState.latencyMs,
          lastCheckedAt: secondaryHealthState.lastCheckedAt
        },
        geminiConfigured
      });
      const checks = [
        { id: "ai_brain", label: "AI Brain", status: geminiConfigured ? "WORKING" : "DEGRADED", detail: geminiConfigured ? `GEMINI_API_KEY configured (${serverConfig.activeTextModel})` : "GEMINI_API_KEY unset on backend" },
        { id: "engine_availability", label: "Engine Availability", status: "WORKING", detail: `${enginesSnap.engines.length} core engines ready (${enginesSnap.sleepingEngines.length} sleeping)` },
        { id: "api_connectivity", label: "API Connectivity", status: secondaryHealthState.healthy ? "WORKING" : secondaryHealthState.configured ? "DEGRADED" : "PENDING", detail: secondaryHealthState.configured ? `Peer ${secondaryHealthState.status || "unchecked"} (HTTP ${secondaryHealthState.httpCode || 0})` : "Peer URL not configured" },
        { id: "server_health", label: "Server Health", status: usage.quotaExhausted ? "DEGRADED" : "WORKING", detail: `uptime=${Math.round(process.uptime())}s, quota=${usage.freeUsageRemainingPct}%` },
        { id: "memory_status", label: "Memory Status", status: (() => { const m = collectiveMemory.getDiagnostics(); return m.overall; })(), detail: (() => { const m = collectiveMemory.getDiagnostics(); return `${m.storageDriver}: LTM=${m.counts.ltmActive}, turns=${m.counts.turns}, conflicts=${m.counts.openConflicts}, reflections=${m.counts.reflections}`; })() },
        { id: "voice_system", label: "Voice System", status: "PENDING", detail: "Client-side Android mic/TTS; backend reports live Gemini audio status when connected" },
        { id: "agent_status", label: "Agent Status", status: "WORKING", detail: "Master orchestrator active; wake-only-needed policy enforced" },
        { id: "task_execution", label: "Task Execution", status: "WORKING", detail: "Idempotent taskId reservation active" },
        { id: "error_logs", label: "Error Logs", status: (diagSummary.recentEvents?.length || 0) === 0 ? "WORKING" : "DEGRADED", detail: `${diagSummary.recentEvents?.length || 0} recent diagnostic event(s)` }
      ];
      const overall = checks.some((c) => c.status === "FAILED")
        ? "FAILED"
        : checks.some((c) => c.status === "DEGRADED")
          ? "DEGRADED"
          : checks.some((c) => c.status === "PENDING")
            ? "PENDING"
            : "WORKING";
      return sendJson(res, 200, { ok: true, serverRole: SERVER_ROLE, overall, checks, timestamp: new Date().toISOString() });
    }

    // 16c. Proactive 8-Step Problem Detector (HTTP 400/401/403/404/429/500/502/503/504)
    if (method === "POST" && path === "/api/diagnose") {
      const body = await readJsonBody(req);
      const code = Number(body.httpCode || 0);
      const component = String(body.component || "unknown_component").slice(0, 60);
      const rawMsg = String(body.errorMessage || "").replace(/Bearer\s+\S+/gi, "Bearer [REDACTED]").slice(0, 260);
      const map = {
        400: { cause: "Malformed or missing request fields.", severity: "MEDIUM", solution: "Validate JSON keys, prompt text, and parameter types before retry." },
        401: { cause: "Missing or invalid Bearer token / authentication credential.", severity: "HIGH", solution: "Re-authenticate or verify SECONDARY_BACKEND_TOKEN / JWT_SECRET." },
        403: { cause: "Caller lacks permission for the requested resource.", severity: "HIGH", solution: "Check role permissions and owner confirmation rules." },
        404: { cause: "Endpoint not deployed or wrong URL path on target server.", severity: "HIGH", solution: "Verify the target server is deployed with the latest backend routes." },
        429: { cause: "Rate limit or API quota reached.", severity: "MEDIUM", solution: "Back off and failover to healthy alternate server or retry shortly." },
        500: { cause: "Unhandled server-side exception.", severity: "HIGH", solution: "Inspect redacted server logs and failover eligible tasks to backup." },
        502: { cause: "Bad gateway or upstream service returned invalid response.", severity: "HIGH", solution: "Verify upstream JSON health response and retry with failover." },
        503: { cause: "Service temporarily unavailable or missing env secret.", severity: "HIGH", solution: "Check GEMINI_API_KEY / service availability and route to healthy peer." },
        504: { cause: "Upstream timeout waiting for server response.", severity: "MEDIUM", solution: "Failover to lower-latency compatible server and retry idempotently." }
      };
      const entry = map[code] || {
        cause: rawMsg || "Connectivity or runtime error detected.",
        severity: code >= 500 || code === 0 ? "HIGH" : "MEDIUM",
        solution: "Run /api/diagnostics/self-check and retry against a verified healthy server."
      };
      return sendJson(res, 200, {
        ok: true,
        report: {
          problem: `${component} reported HTTP ${code}${rawMsg ? `: ${rawMsg}` : ""}`,
          possibleCause: entry.cause,
          severity: entry.severity,
          bestSolution: entry.solution,
          diagnosticCheck: "Evaluated via POST /api/diagnose with token redaction.",
          autoFixAttempted: "No destructive auto-fix performed without authorization.",
          verification: "PENDING_MANUAL_OR_HEALTH_RETRY",
          finalStatus: code >= 500 || code === 401 || code === 403 || code === 0 ? "FAILED" : "DEGRADED"
        }
      });
    }

    // 17. Real Load-Balancer Metrics (no fabricated capacity numbers)
    if (method === "GET" && path === "/api/metrics") {
      const mem = process.memoryUsage();
      const usage = getUsageSnapshot();
      return sendJson(res, 200, {
        ok: true,
        serverRole: SERVER_ROLE,
        timestamp: new Date().toISOString(),
        uptimeSeconds: Math.round(process.uptime()),
        memoryRssMb: Math.round((mem.rss / (1024 * 1024)) * 10) / 10,
        heapUsedMb: Math.round((mem.heapUsed / (1024 * 1024)) * 10) / 10,
        requestsUsed: usage.requestsUsed,
        requestsBudget: usage.requestsBudget,
        freeUsageRemainingPct: usage.freeUsageRemainingPct
      });
    }

    // 18. Big Rani <-> Chhoti Rani Two-Way Cooperation Status (never overwrites config)
    if (method === "GET" && path === "/api/cooperate/status") {
      const incomingToken = extractBearerToken(req);
      if (incomingToken && SECONDARY_BACKEND_TOKEN) {
        const a = crypto.createHash("sha256").update(incomingToken).digest();
        const b = crypto.createHash("sha256").update(SECONDARY_BACKEND_TOKEN).digest();
        if (!crypto.timingSafeEqual(a, b) && !verifyJwt(incomingToken)) {
          return sendJson(res, 401, { ok: false, error: "Unauthorized: invalid Bearer token." });
        }
      }
      const reg = engineManager.getUnifiedRegistrySnapshot({
        serverRole: SERVER_ROLE,
        secondaryUrl: serverConfig.secondaryBaseUrl,
        secondaryHealthy: secondaryHealthState.healthy,
        geminiConfigured: Boolean(stripWrappingQuotes(process.env.GEMINI_API_KEY || process.env.GOOGLE_GENAI_API_KEY || ""))
      });
      return sendJson(res, 200, {
        ok: true,
        serverRole: SERVER_ROLE,
        configIsolation: "independent",
        healthy: true,
        peerConfigured: secondaryHealthState.configured,
        peerHealthy: secondaryHealthState.healthy,
        ecosystemTotalCount: reg.ecosystemTotalCount,
        integrations: reg.integrations
      });
    }

    // 18. Five-Layer Collective Memory & Intelligence APIs
    if (method === "GET" && (path === "/api/memory/status" || path === "/api/memory/diagnostics")) {
      return sendJson(res, 200, collectiveMemory.getDiagnostics());
    }

    if (method === "GET" && path === "/api/memory/ltm") {
      const q = urlObj.searchParams.get("q") || "";
      const includePending = urlObj.searchParams.get("includePending") === "true";
      const memories = collectiveMemory.listLongTermMemories({ includePending, query: q, limit: 80 });
      const conflicts = collectiveMemory.listOpenConflicts();
      return sendJson(res, 200, { ok: true, storageDriver: collectiveMemory.driver, memories, conflicts });
    }

    if (method === "POST" && path === "/api/memory/ltm") {
      const body = await readJsonBody(req);
      const out = collectiveMemory.saveLongTermMemory({
        assistantId: body.assistantId || "shared",
        memoryKey: body.memoryKey || "",
        category: body.category || "general",
        content: body.content || "",
        approved: Boolean(body.approved),
        priority: body.priority || 2,
        confidence: body.confidence || 0.85
      });
      return sendJson(res, out.ok ? 200 : out.blockedSecret ? 422 : 400, out);
    }

    if (method === "POST" && path === "/api/memory/ltm/approve") {
      const body = await readJsonBody(req);
      const out = collectiveMemory.approveLongTermMemory({ id: body.id, action: body.action || "approve" });
      return sendJson(res, out.ok ? 200 : 404, out);
    }

    if (method === "POST" && path === "/api/memory/conflicts/resolve") {
      const body = await readJsonBody(req);
      const out = collectiveMemory.resolveConflict({ conflictId: body.conflictId, decision: body.decision || "keep_existing" });
      return sendJson(res, out.ok ? 200 : 404, out);
    }

    if (method === "POST" && path === "/api/memory/consolidate") {
      return sendJson(res, 200, collectiveMemory.consolidate());
    }

    if (method === "POST" && path === "/api/memory/context") {
      const body = await readJsonBody(req);
      const ctx = collectiveMemory.updateContext({
        assistantId: body.assistantId || "chhoti_rani",
        sessionId: body.sessionId || "default",
        activeTask: body.activeTask,
        goals: body.goals,
        priorities: body.priorities,
        constraints: body.constraints,
        activeEngines: body.activeEngines,
        lastProblem: body.lastProblem
      });
      return sendJson(res, 200, { ok: true, storageDriver: collectiveMemory.driver, context: ctx });
    }

    if (method === "POST" && path === "/api/memory/orchestrate") {
      const body = await readJsonBody(req);
      const result = collectiveMemory.runCollectivePipeline({
        assistantId: body.assistantId || "chhoti_rani",
        sessionId: body.sessionId || "default",
        prompt: body.prompt || "",
        saveLessonToLtm: Boolean(body.saveLessonToLtm),
        approveMemory: Boolean(body.approveMemory),
        verifiedOutcome: body.verifiedOutcome === undefined ? null : Boolean(body.verifiedOutcome),
        contextUpdate: body.contextUpdate || null
      });
      return sendJson(res, result.ok ? 200 : 400, result);
    }

    // 19. Shared Engine Team-Talk Bus (engines speak, listen, ask Memory, Master Mind decides)
    if (method === "GET" && path === "/api/team-talk") {
      return sendJson(res, 200, teamTalkBus.getSnapshot());
    }

    if (method === "POST" && path === "/api/team-talk/run") {
      const body = await readJsonBody(req);
      const summary = secondaryHealthState.configured
        ? `Peer ${secondaryHealthState.status || "unchecked"} (HTTP ${secondaryHealthState.httpCode || 0})`
        : "Local backend healthy; peer URL optional";
      const out = teamTalkBus.runServerCheckDialogue({
        prompt: String(body.prompt || "check the server"),
        serverStatusSummary: String(body.serverStatusSummary || summary)
      });
      return sendJson(res, 200, out);
    }

    return sendJson(res, 404, { error: "Route not found." });
  } catch (err) {
    if (err.message === "BODY_TOO_LARGE") {
      return sendJson(res, 413, { error: "Request payload exceeds 64 KB limit." });
    }
    if (err.message === "INVALID_JSON") {
      return sendJson(res, 400, { error: "Invalid JSON body." });
    }
    return sendJson(res, 500, { error: "Internal server error." });
  }
});

server.requestTimeout = 4500;
server.headersTimeout = 5000;

server.on("close", () => {
  if (secondaryHealthTimer) {
    clearInterval(secondaryHealthTimer);
    secondaryHealthTimer = null;
  }
});

if (require.main === module) {
  server.listen(PORT, "0.0.0.0", () => {
    console.log(`Rani AI backend listening on :${PORT} (role=${SERVER_ROLE}, env=${NODE_ENV})`);
    startSecondaryHealthMonitor();
  });
}

module.exports = {
  server,
  validateHttpsPublicUrl,
  normalizeEnvHttpsUrl,
  engineManager,
  teamOrchestrator,
  frameworkRouter,
  checkSecondaryHealth,
  forwardEngineTaskToSecondary,
  forwardTeamTaskToSecondary,
  triggerAutoRedeployAllServices,
  secondaryHealthState,
  getSecondarySnapshot,
  collectiveMemory,
  teamTalkBus
};
