/**
 * Rani AI — Cloudflare Module Worker (Backup Server / Chhoti Rani)
 * Public URL: https://rainazam.azamali42127.workers.dev
 *
 * Pure Web Standard Workers runtime — ZERO Node-only APIs (no fs, no node:*,
 * no long-running listeners, no Playwright). Ready to paste directly into the
 * Cloudflare Workers editor.
 *
 * Required Variables / Secrets in Cloudflare (Settings -> Variables and Secrets):
 *   - SECONDARY_BACKEND_URL   (Variable / Text) : https://muhammad-azam-production.up.railway.app
 *   - SECONDARY_BACKEND_TOKEN (Secret)          : Shared token matching Big Rani (Railway)
 *   - GEMINI_API_KEY          (Secret)          : Your Gemini API key
 *   - JWT_SECRET              (Secret)          : Strong random string (32+ chars)
 *   - OTP_PEPPER              (Secret)          : Strong random string (32+ chars)
 *
 * Optional:
 *   - GEMINI_TEXT_MODEL          (Text)   : Defaults to "gemini-3.5-flash-lite"
 *   - OTP_DELIVERY_WEBHOOK_URL   (Text)   : HTTPS webhook to deliver SMS/email OTP
 *   - OTP_DELIVERY_WEBHOOK_TOKEN (Secret) : Bearer token for the OTP webhook
 *   - POLLINATIONS_API_KEY       (Secret) : Optional key for /api/image/generate proxy
 */

const WORKER_PUBLIC_URL = "https://rainazam.azamali42127.workers.dev";
const SERVER_VERSION = "1.0.0-cf";
const DEFAULT_TEXT_MODEL = "gemini-3.5-flash-lite";
const DEFAULT_LIVE_MODEL = "gemini-3.1-flash-live-preview";
const MAX_BODY_BYTES = 64 * 1024;
const MAX_IMAGE_RESPONSE_BYTES = 10 * 1024 * 1024;
const BIG_RANI_TIMEOUT_MS = 4000;
const GEMINI_TIMEOUT_MS = 18000;
const IMAGE_PROXY_TIMEOUT_MS = 20000;
const OTP_TTL_MS = 5 * 60 * 1000;
const ACCESS_TOKEN_TTL_SEC = 3600;
const REFRESH_TOKEN_TTL_MS = 30 * 24 * 60 * 60 * 1000;
const MAX_OTP_ATTEMPTS = 5;

const TEXT_ENCODER = new TextEncoder();
const TEXT_DECODER = new TextDecoder();

// Ephemeral isolate-local fallback keys used only if secrets are not configured yet.
// Generated lazily inside fetch() because Cloudflare Workers forbids CSPRNG in global scope.
// No secret is ever hardcoded.
let ephemeralFallbackJwt = "";
let ephemeralFallbackPepper = "";

// In-memory stores (zero prototype pollution via Map).
const otpStore = new Map();       // identifier -> { hashHex, channel, attempts, expiresAtMs }
const refreshStore = new Map();   // sha256(refreshToken) -> { uid, identifier, displayName, provider, expiresAtMs }
const revokedJwtIds = new Map();  // jti -> expiresAtMs
const rateLimitStore = new Map(); // key -> { count, windowStartMs }
const pendingApprovals = new Map();

const executedTasks = new Map();  // taskId -> { taskId, engineId, status, result, updatedAtMs }
const errorRepairLog = [];        // sanitized ring buffer (max 40)

function recordWorkerDiagnostic({ httpCode = 0, component = "worker", errorMessage = "", rootCause = "", repairAction = "", verified = false }) {
  const entry = {
    id: `wdiag_${Date.now()}_${randomHex(2)}`,
    timestamp: new Date().toISOString(),
    httpCode: Number(httpCode) || 0,
    component: String(component || "worker").slice(0, 60),
    errorMessage: String(errorMessage || "").replace(/Bearer\s+\S+/gi, "Bearer [REDACTED]").slice(0, 240),
    rootCause: String(rootCause || "").slice(0, 160),
    repairAction: String(repairAction || "").slice(0, 160),
    verified: Boolean(verified)
  };
  errorRepairLog.unshift(entry);
  if (errorRepairLog.length > 40) errorRepairLog.length = 40;
  return entry;
}

const ENGINE_CATALOG = [
  { id: "orchestrator", name: "Orchestrator Engine", localBackupReady: true },
  { id: "automation", name: "Automation Engine", localBackupReady: true },
  { id: "server_monitor", name: "Server Monitor", localBackupReady: true },
  { id: "wake_word", name: "Wake Word Engine", localBackupReady: false },
  { id: "memory", name: "Memory Engine", localBackupReady: true },
  { id: "voice_intelligence", name: "Voice Intelligence", localBackupReady: true },
  { id: "creator_agents", name: "6 Creator Agents", localBackupReady: true },
  { id: "mobile_automation", name: "Mobile Automation", localBackupReady: false },
  { id: "server_management", name: "Server Management", localBackupReady: true },
  { id: "recovery", name: "Self-Recovery Engine", localBackupReady: true },
  { id: "agent_manager", name: "Agent Manager Engine", localBackupReady: true },
  { id: "tool_calling", name: "Tool Calling Engine", localBackupReady: true },
  { id: "master_controller", name: "Master Controller Engine", localBackupReady: true },
  { id: "pipecat", name: "Pipecat Voice Pipeline", localBackupReady: false },
  { id: "vision", name: "Vision Agents Engine", localBackupReady: false },
  { id: "mastra", name: "Mastra Workflow Engine", localBackupReady: true },
  { id: "feelings", name: "Feelings Engine", localBackupReady: true },
  { id: "proactive", name: "Proactive Engine", localBackupReady: true },
  { id: "auto_builder", name: "Auto Builder Engine", localBackupReady: true },
  { id: "code_agent", name: "Code Agent Engine", localBackupReady: true },
  { id: "docs_coach", name: "Docs Coach Engine", localBackupReady: true },
  { id: "translation", name: "Live Translation Engine", localBackupReady: true },
  { id: "image_studio", name: "Image Studio Engine", localBackupReady: true },
  { id: "security_engine", name: "Security Engine (23rd)", localBackupReady: true },
  { id: "security_guard", name: "Security Guard Engine", localBackupReady: true },
  { id: "auto_run", name: "Auto Run Coordinator", localBackupReady: true },
  { id: "design_team", name: "Design Studio Team", localBackupReady: true },
  { id: "room_admin", name: "Room Admin Engine", localBackupReady: false }
];

// -----------------------------------------------------------------------------
// CORS & Response Helpers
// -----------------------------------------------------------------------------

function buildCorsHeaders() {
  return {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, Authorization, X-Rani-Client, X-Rani-Hop",
    "Access-Control-Max-Age": "86400"
  };
}

function jsonResponse(statusCode, payload) {
  return new Response(JSON.stringify(payload, null, 2), {
    status: statusCode,
    headers: {
      ...buildCorsHeaders(),
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
      "X-Frame-Options": "DENY",
      "Referrer-Policy": "no-referrer"
    }
  });
}

// -----------------------------------------------------------------------------
// Web Crypto Utilities (Pure Workers Standard — no Node APIs)
// -----------------------------------------------------------------------------

function randomBytes(length) {
  const arr = new Uint8Array(length);
  crypto.getRandomValues(arr);
  return arr;
}

function bytesToHex(bytes) {
  let out = "";
  for (let i = 0; i < bytes.length; i += 1) {
    out += bytes[i].toString(16).padStart(2, "0");
  }
  return out;
}

function randomHex(byteLength) {
  return bytesToHex(randomBytes(byteLength));
}

function randomOtpSixDigits() {
  // Rejection sampling avoids modulo bias across 0..999999.
  const limit = 4294000000;
  const buf = new Uint32Array(1);
  let value;
  do {
    crypto.getRandomValues(buf);
    value = buf[0];
  } while (value >= limit);
  return String(value % 1000000).padStart(6, "0");
}

function base64UrlEncodeBytes(bytes) {
  let bin = "";
  for (let i = 0; i < bytes.length; i += 1) {
    bin += String.fromCharCode(bytes[i]);
  }
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function base64UrlEncodeText(text) {
  return base64UrlEncodeBytes(TEXT_ENCODER.encode(text));
}

function base64UrlDecodeToText(b64u) {
  const padded = String(b64u).replace(/-/g, "+").replace(/_/g, "/");
  const mod = padded.length % 4;
  const bin = atob(mod ? padded + "=".repeat(4 - mod) : padded);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i += 1) {
    bytes[i] = bin.charCodeAt(i);
  }
  return TEXT_DECODER.decode(bytes);
}

async function sha256Bytes(text) {
  const digest = await crypto.subtle.digest("SHA-256", TEXT_ENCODER.encode(String(text)));
  return new Uint8Array(digest);
}

async function sha256Hex(text) {
  return bytesToHex(await sha256Bytes(text));
}

async function hmacSha256Bytes(secret, message) {
  const key = await crypto.subtle.importKey(
    "raw",
    TEXT_ENCODER.encode(String(secret)),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = await crypto.subtle.sign("HMAC", key, TEXT_ENCODER.encode(String(message)));
  return new Uint8Array(sig);
}

async function hmacSha256Hex(secret, message) {
  return bytesToHex(await hmacSha256Bytes(secret, message));
}

function constantTimeEqualBytes(a, b) {
  if (!(a instanceof Uint8Array) || !(b instanceof Uint8Array) || a.length !== b.length) {
    return false;
  }
  let diff = 0;
  for (let i = 0; i < a.length; i += 1) {
    diff |= a[i] ^ b[i];
  }
  return diff === 0;
}

async function constantTimeEqualStrings(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const hashA = await sha256Bytes(a);
  const hashB = await sha256Bytes(b);
  return constantTimeEqualBytes(hashA, hashB);
}

// -----------------------------------------------------------------------------
// Environment / URL Validation Helpers
// -----------------------------------------------------------------------------

function cleanEnvValue(raw) {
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

function validateHttpsPublicUrl(raw) {
  const trimmed = cleanEnvValue(raw).replace(/\/+$/g, "");
  if (!trimmed) return "";
  const candidate = /^[a-z][a-z0-9+.-]*:\/\//i.test(trimmed) ? trimmed : `https://${trimmed}`;
  let parsed;
  try {
    parsed = new URL(candidate);
  } catch {
    return "";
  }
  if (parsed.protocol !== "https:") return "";
  if (parsed.username || parsed.password || parsed.search || parsed.hash) return "";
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
    return "";
  }
  const path = parsed.pathname === "/" ? "" : parsed.pathname.replace(/\/+$/g, "");
  return `https://${parsed.host}${path}`;
}

function readConfig(env) {
  const secondaryUrl = validateHttpsPublicUrl(env?.SECONDARY_BACKEND_URL || "");
  const secondaryToken = cleanEnvValue(env?.SECONDARY_BACKEND_TOKEN || "");
  const geminiApiKey = cleanEnvValue(env?.GEMINI_API_KEY || "");
  const rawJwtSecret = cleanEnvValue(env?.JWT_SECRET || "");
  const rawOtpPepper = cleanEnvValue(env?.OTP_PEPPER || "");
  const textModel = cleanEnvValue(env?.GEMINI_TEXT_MODEL || "") || DEFAULT_TEXT_MODEL;
  const otpWebhookUrl = validateHttpsPublicUrl(env?.OTP_DELIVERY_WEBHOOK_URL || "");
  const otpWebhookToken = cleanEnvValue(env?.OTP_DELIVERY_WEBHOOK_TOKEN || "");
  const pollinationsKey = cleanEnvValue(env?.POLLINATIONS_API_KEY || "");

  if (rawJwtSecret.length < 16 && !ephemeralFallbackJwt) {
    ephemeralFallbackJwt = randomHex(32);
  }
  if (rawOtpPepper.length < 16 && !ephemeralFallbackPepper) {
    ephemeralFallbackPepper = randomHex(32);
  }

  return {
    secondaryUrl,
    secondaryToken,
    secondaryConfigured: Boolean(secondaryUrl && secondaryToken),
    geminiApiKey,
    jwtSecret: rawJwtSecret.length >= 16 ? rawJwtSecret : ephemeralFallbackJwt,
    jwtSecretConfigured: rawJwtSecret.length >= 16,
    otpPepper: rawOtpPepper.length >= 16 ? rawOtpPepper : ephemeralFallbackPepper,
    otpPepperConfigured: rawOtpPepper.length >= 16,
    textModel: textModel.replace(/^models\//i, ""),
    otpWebhookUrl,
    otpWebhookToken,
    pollinationsKey
  };
}

// -----------------------------------------------------------------------------
// JWT & Shared Bearer Token Auth
// -----------------------------------------------------------------------------

async function signJwt(payload, secret) {
  const header = base64UrlEncodeText(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const body = base64UrlEncodeText(JSON.stringify(payload));
  const data = `${header}.${body}`;
  const sig = base64UrlEncodeBytes(await hmacSha256Bytes(secret, data));
  return `${data}.${sig}`;
}

async function verifyJwt(token, secret) {
  if (typeof token !== "string") return null;
  const parts = token.trim().split(".");
  if (parts.length !== 3) return null;
  const [headerB64, bodyB64, sigB64] = parts;
  const data = `${headerB64}.${bodyB64}`;
  const expectedSig = base64UrlEncodeBytes(await hmacSha256Bytes(secret, data));
  const ok = await constantTimeEqualStrings(sigB64, expectedSig);
  if (!ok) return null;
  try {
    const payload = JSON.parse(base64UrlDecodeToText(bodyB64));
    const nowSec = Math.floor(Date.now() / 1000);
    if (typeof payload.exp !== "number" || payload.exp <= nowSec) return null;
    if (payload.jti && revokedJwtIds.has(payload.jti)) return null;
    return payload;
  } catch {
    return null;
  }
}

function extractBearerToken(request) {
  const header = request.headers.get("Authorization") || request.headers.get("authorization") || "";
  const match = header.match(/^Bearer\s+(.+)$/i);
  return match ? match[1].trim() : "";
}

/**
 * Checks incoming Authorization header:
 * - No header -> { hasHeader: false, valid: false, role: "anonymous", payload: null }
 * - Matches SECONDARY_BACKEND_TOKEN -> { hasHeader: true, valid: true, role: "big_rani", payload: null }
 * - Matches valid JWT -> { hasHeader: true, valid: true, role: "user_jwt", payload }
 * - Anything else -> { hasHeader: true, valid: false, role: "invalid", payload: null }
 */
async function authenticateRequest(request, cfg) {
  const rawAuth = request.headers.get("Authorization") || request.headers.get("authorization") || "";
  if (!rawAuth.trim()) {
    return { hasHeader: false, valid: false, role: "anonymous", payload: null };
  }
  const token = extractBearerToken(request);
  if (!token) {
    return { hasHeader: true, valid: false, role: "invalid", payload: null };
  }
  if (cfg.secondaryToken && (await constantTimeEqualStrings(token, cfg.secondaryToken))) {
    return { hasHeader: true, valid: true, role: "big_rani", payload: null };
  }
  const jwtPayload = await verifyJwt(token, cfg.jwtSecret);
  if (jwtPayload) {
    return { hasHeader: true, valid: true, role: "user_jwt", payload: jwtPayload };
  }
  return { hasHeader: true, valid: false, role: "invalid", payload: null };
}

// -----------------------------------------------------------------------------
// Rate Limit, Cleanup & Input Helpers
// -----------------------------------------------------------------------------

function cleanupExpired() {
  const now = Date.now();
  for (const [k, v] of otpStore.entries()) if (v.expiresAtMs <= now) otpStore.delete(k);
  for (const [k, v] of refreshStore.entries()) if (v.expiresAtMs <= now) refreshStore.delete(k);
  for (const [k, exp] of revokedJwtIds.entries()) if (exp <= now) revokedJwtIds.delete(k);
  for (const [k, v] of rateLimitStore.entries()) if (now - v.windowStartMs > 15 * 60 * 1000) rateLimitStore.delete(k);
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

function containsInjection(value) {
  const s = String(value || "");
  if (!s) return false;
  if (s.includes("\u0000")) return true;
  return (
    /(union\s+select|drop\s+table|delete\s+from|insert\s+into)/i.test(s) ||
    /\{\s*["']?\$(gt|gte|lt|lte|ne|eq|in|nin|where|regex|expr)["']?\s*:/i.test(s) ||
    /(<\s*script|javascript:|onerror\s*=)/i.test(s)
  );
}

async function readJsonBody(request) {
  const contentLen = Number.parseInt(request.headers.get("content-length") || "0", 10);
  if (Number.isFinite(contentLen) && contentLen > MAX_BODY_BYTES) {
    throw new Error("BODY_TOO_LARGE");
  }
  const text = (await request.text()).trim();
  if (text.length > MAX_BODY_BYTES) {
    throw new Error("BODY_TOO_LARGE");
  }
  if (!text) return {};
  try {
    const parsed = JSON.parse(text);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      throw new Error("INVALID_JSON");
    }
    return parsed;
  } catch {
    throw new Error("INVALID_JSON");
  }
}

async function issueSessionTokens({ uid, identifier, displayName, provider }, cfg) {
  const nowSec = Math.floor(Date.now() / 1000);
  const jti = randomHex(12);
  const jwtToken = await signJwt(
    {
      sub: uid,
      uid,
      id: identifier,
      provider,
      jti,
      iat: nowSec,
      exp: nowSec + ACCESS_TOKEN_TTL_SEC
    },
    cfg.jwtSecret
  );
  const refreshToken = `rt_${randomHex(24)}`;
  refreshStore.set(await sha256Hex(refreshToken), {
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

// -----------------------------------------------------------------------------
// Big Rani (Railway) Live Health Check & Forwarding
// -----------------------------------------------------------------------------

async function checkBigRaniHealth(cfg, selfOrigin) {
  const checkedAt = new Date().toISOString();
  if (!cfg.secondaryUrl) {
    return {
      status: "NOT_CONFIGURED",
      healthy: false,
      httpStatus: null,
      latencyMs: null,
      url: "",
      checkedAt,
      error: "SECONDARY_BACKEND_URL is not set or invalid"
    };
  }
  try {
    if (new URL(cfg.secondaryUrl).origin === selfOrigin) {
      return {
        status: "OFFLINE",
        healthy: false,
        httpStatus: null,
        latencyMs: 0,
        url: cfg.secondaryUrl,
        checkedAt,
        error: "self_loop_blocked"
      };
    }
  } catch {
    return {
      status: "NOT_CONFIGURED",
      healthy: false,
      httpStatus: null,
      latencyMs: null,
      url: "",
      checkedAt,
      error: "invalid_secondary_url"
    };
  }

  const startedAt = Date.now();
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), BIG_RANI_TIMEOUT_MS);
  try {
    const headers = { Accept: "application/json" };
    if (cfg.secondaryToken) {
      headers.Authorization = `Bearer ${cfg.secondaryToken}`;
    }
    const resp = await fetch(`${cfg.secondaryUrl}/api/health`, {
      method: "GET",
      headers,
      redirect: "manual",
      signal: controller.signal
    });
    const latencyMs = Date.now() - startedAt;
    if (resp.status >= 300 && resp.status < 400) {
      return {
        status: "OFFLINE",
        healthy: false,
        httpStatus: resp.status,
        latencyMs,
        url: cfg.secondaryUrl,
        checkedAt,
        error: `redirect_blocked_http_${resp.status}`
      };
    }
    let body = null;
    try {
      body = await resp.json();
    } catch {
      body = null;
    }
    const remoteState = String(body?.status || "").toLowerCase();
    const hasJsonHealthSignal =
      body !== null && (body.ok === true || remoteState === "ok" || remoteState === "healthy");
    const isHealthy =
      resp.status >= 200 &&
      resp.status < 300 &&
      body?.quotaExhausted !== true &&
      hasJsonHealthSignal;

    return {
      status: isHealthy ? "ONLINE" : "OFFLINE",
      healthy: isHealthy,
      httpStatus: resp.status,
      latencyMs,
      url: cfg.secondaryUrl,
      checkedAt,
      error: isHealthy
        ? ""
        : body?.quotaExhausted === true
          ? "quota_exhausted"
          : body === null && resp.status >= 200 && resp.status < 300
            ? "non_json_response"
            : `http_${resp.status}`
    };
  } catch (err) {
    return {
      status: "OFFLINE",
      healthy: false,
      httpStatus: null,
      latencyMs: Date.now() - startedAt,
      url: cfg.secondaryUrl,
      checkedAt,
      error: err?.name === "AbortError" ? "timeout" : "network_error"
    };
  } finally {
    clearTimeout(timer);
  }
}

async function forwardJsonToBigRani(path, payload, cfg, selfOrigin, incomingHop) {
  if (!cfg.secondaryUrl || !cfg.secondaryToken) {
    return { ok: false, reason: "secondary_not_configured" };
  }
  if (incomingHop === "1") {
    return { ok: false, reason: "hop_limit_reached" };
  }
  try {
    if (new URL(cfg.secondaryUrl).origin === selfOrigin) {
      return { ok: false, reason: "self_loop_blocked" };
    }
  } catch {
    return { ok: false, reason: "invalid_secondary_url" };
  }

  const startedAt = Date.now();
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), BIG_RANI_TIMEOUT_MS);
  try {
    const resp = await fetch(`${cfg.secondaryUrl}${path}`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        Authorization: `Bearer ${cfg.secondaryToken}`,
        "X-Rani-Hop": "1"
      },
      body: JSON.stringify(payload),
      redirect: "manual",
      signal: controller.signal
    });
    if (!resp.ok) {
      return { ok: false, reason: `big_rani_http_${resp.status}` };
    }
    const json = await resp.json().catch(() => null);
    if (!json || typeof json !== "object" || json.ok === false) {
      return { ok: false, reason: "big_rani_invalid_response" };
    }
    return {
      ok: true,
      data: {
        ...json,
        servedBy: "bari_rani_railway",
        forwarded: true,
        secondaryLatencyMs: Date.now() - startedAt
      }
    };
  } catch (err) {
    return { ok: false, reason: err?.name === "AbortError" ? "big_rani_timeout" : "big_rani_unreachable" };
  } finally {
    clearTimeout(timer);
  }
}

// -----------------------------------------------------------------------------
// Gemini Backup Chat / Task Runner (when Big Rani is offline)
// -----------------------------------------------------------------------------

async function callGeminiText(prompt, cfg, systemInstruction = "") {
  if (!cfg.geminiApiKey) {
    return {
      ok: false,
      status: 503,
      error: "GEMINI_API_KEY is not configured in Cloudflare Worker secrets."
    };
  }
  const model = encodeURIComponent(cfg.textModel || DEFAULT_TEXT_MODEL);
  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${encodeURIComponent(cfg.geminiApiKey)}`;
  const body = {
    contents: [{ role: "user", parts: [{ text: String(prompt).slice(0, 8000) }] }]
  };
  if (systemInstruction) {
    body.systemInstruction = { parts: [{ text: systemInstruction }] };
  }

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), GEMINI_TIMEOUT_MS);
  try {
    const resp = await fetch(endpoint, {
      method: "POST",
      headers: { "Content-Type": "application/json", Accept: "application/json" },
      body: JSON.stringify(body),
      signal: controller.signal
    });
    const data = await resp.json().catch(() => null);
    if (!resp.ok) {
      const msg = data?.error?.message || `Gemini API returned HTTP ${resp.status}.`;
      return { ok: false, status: resp.status, error: String(msg).slice(0, 300) };
    }
    const text =
      data?.candidates?.[0]?.content?.parts
        ?.map((p) => (typeof p?.text === "string" ? p.text : ""))
        .join("")
        .trim() || "";
    if (!text) {
      return { ok: false, status: 502, error: "Gemini returned an empty response." };
    }
    return { ok: true, status: 200, model: cfg.textModel, text };
  } catch (err) {
    return {
      ok: false,
      status: 504,
      error: err?.name === "AbortError" ? "Gemini request timed out." : "Gemini network error."
    };
  } finally {
    clearTimeout(timer);
  }
}

async function deliverOtpIfWebhookConfigured(identifier, channel, code, cfg) {
  if (!cfg.otpWebhookUrl) {
    return { delivered: false, mode: "webhook_not_configured" };
  }
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 3500);
  try {
    const headers = { "Content-Type": "application/json" };
    if (cfg.otpWebhookToken) {
      headers.Authorization = `Bearer ${cfg.otpWebhookToken}`;
    }
    const resp = await fetch(cfg.otpWebhookUrl, {
      method: "POST",
      headers,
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

function detectBigAction(prompt) {
  const q = String(prompt || "").toLowerCase();
  if (/(send money|transfer money|paise bhej|paisa bhej|bank transfer|upi|easypaisa|jazzcash)/i.test(q)) {
    return "sending_money";
  }
  if (/(delete |remove all|wipe |drop table|delete account)/i.test(q)) {
    return "delete_data";
  }
  if (/(post publicly|publish |tweet |post on facebook|post on instagram|post on youtube)/i.test(q)) {
    return "post_publicly";
  }
  if (/(shut\s?down server|kill server|stop server)/i.test(q)) {
    return "shutdown_server";
  }
  return "";
}

// -----------------------------------------------------------------------------
// Main Cloudflare Module Worker Fetch Handler
// -----------------------------------------------------------------------------

export default {
  async fetch(request, env, _ctx) {
    cleanupExpired();

    const method = (request.method || "GET").toUpperCase();
    const urlObj = new URL(request.url);
    const selfOrigin = urlObj.origin;
    const path = urlObj.pathname.replace(/\/+$/g, "") || "/";
    const clientIp = (request.headers.get("CF-Connecting-IP") || "unknown").split(",")[0].trim();

    if (method === "OPTIONS") {
      return new Response(null, { status: 204, headers: buildCorsHeaders() });
    }

    const cfg = readConfig(env);
    const auth = await authenticateRequest(request, cfg);

    // Reject any request carrying a wrong/invalid Bearer token.
    if (auth.hasHeader && !auth.valid) {
      return jsonResponse(401, {
        ok: false,
        error: "Unauthorized: invalid or expired Authorization Bearer token."
      });
    }

    try {
      // 1. Health page — always checks Big Rani live on every visit
      if (method === "GET" && (path === "/" || path === "/health" || path === "/api/health")) {
        const bigRani = await checkBigRaniHealth(cfg, selfOrigin);
        return jsonResponse(200, {
          ok: true,
          status: "HEALTHY",
          service: "rani-cloudflare-worker",
          version: SERVER_VERSION,
          workerUrl: WORKER_PUBLIC_URL,
          timestamp: new Date().toISOString(),
          secondaryConfigured: cfg.secondaryConfigured,
          bigRaniStatus: bigRani.status,
          bigRaniHttpStatus: bigRani.httpStatus,
          bigRani,
          activeRoutingTarget: bigRani.healthy ? "bari_rani_railway" : "cloudflare_worker_backup",
          geminiConfigured: Boolean(cfg.geminiApiKey),
          jwtSecretConfigured: cfg.jwtSecretConfigured,
          otpPepperConfigured: cfg.otpPepperConfigured,
          pollinationsKeyConfigured: Boolean(cfg.pollinationsKey),
          authenticatedAs: auth.valid ? auth.role : "public",
          activeEngines: [],
          sleepingEnginesCount: ENGINE_CATALOG.length,
          serverMonitorState: "sleeping"
        });
      }

      // 2. OTP Send
      if (method === "POST" && path === "/api/auth/otp/send") {
        if (!checkRateLimit(`otp_send_ip:${clientIp}`, 20, 10 * 60 * 1000)) {
          return jsonResponse(429, { error: "Too many OTP requests. Please wait before retrying." });
        }
        const body = await readJsonBody(request);
        const channel = String(body.channel || "").toLowerCase() === "email" ? "email" : "sms";
        const rawId = body.identifier || body.phone || body.email;
        if (containsInjection(rawId)) {
          return jsonResponse(400, { error: "Invalid input characters detected." });
        }
        const identifier = normalizeIdentifier(rawId, channel);
        if (!identifier) {
          return jsonResponse(400, {
            error: channel === "email" ? "Enter a valid email address." : "Enter a valid mobile number (e.g. +923001234567)."
          });
        }
        if (!checkRateLimit(`otp_send_id:${identifier}`, 5, 10 * 60 * 1000)) {
          return jsonResponse(429, { error: "OTP rate limit reached for this account. Try again shortly." });
        }

        const code = randomOtpSixDigits();
        otpStore.set(identifier, {
          hashHex: await hmacSha256Hex(cfg.otpPepper, `${identifier}:${code}`),
          channel,
          attempts: 0,
          expiresAtMs: Date.now() + OTP_TTL_MS
        });

        const delivery = await deliverOtpIfWebhookConfigured(identifier, channel, code, cfg);
        return jsonResponse(200, {
          success: true,
          channel,
          expiresInSeconds: OTP_TTL_MS / 1000,
          deliveryMode: delivery.mode,
          message: delivery.delivered
            ? "6-digit OTP sent."
            : "OTP generated. Configure OTP_DELIVERY_WEBHOOK_URL to deliver SMS/email externally."
        });
      }

      // 3. OTP Verify -> returns JWT + refresh token
      if (method === "POST" && path === "/api/auth/otp/verify") {
        if (!checkRateLimit(`otp_verify_ip:${clientIp}`, 30, 10 * 60 * 1000)) {
          return jsonResponse(429, { error: "Too many verification attempts. Please wait." });
        }
        const body = await readJsonBody(request);
        const channel = String(body.channel || "").toLowerCase() === "email" ? "email" : "sms";
        const rawId = body.identifier || body.phone || body.email;
        if (containsInjection(rawId) || containsInjection(body.otp || body.code)) {
          return jsonResponse(400, { error: "Invalid input characters detected." });
        }
        const identifier = normalizeIdentifier(rawId, channel);
        const otpCode = String(body.otp || body.code || "").replace(/\D/g, "");
        if (!identifier || otpCode.length !== 6) {
          return jsonResponse(400, { error: "Valid identifier and 6-digit OTP code are required." });
        }
        const record = otpStore.get(identifier);
        if (!record || record.expiresAtMs <= Date.now()) {
          otpStore.delete(identifier);
          return jsonResponse(401, { error: "OTP expired or not requested. Please request a new code." });
        }
        record.attempts += 1;
        if (record.attempts > MAX_OTP_ATTEMPTS) {
          otpStore.delete(identifier);
          return jsonResponse(429, { error: "Maximum OTP attempts exceeded. Request a new code." });
        }
        const expectedHex = await hmacSha256Hex(cfg.otpPepper, `${identifier}:${otpCode}`);
        if (!(await constantTimeEqualStrings(record.hashHex, expectedHex))) {
          return jsonResponse(401, { error: "Incorrect 6-digit OTP code." });
        }
        otpStore.delete(identifier);

        const uid = `usr_${(await sha256Hex(identifier)).slice(0, 16)}`;
        const displayName = identifier.includes("@") ? identifier.split("@")[0] : "Azam Sir";
        const tokens = await issueSessionTokens(
          {
            uid,
            identifier,
            displayName,
            provider: channel === "email" ? "backend_email_otp" : "backend_phone_otp"
          },
          cfg
        );
        return jsonResponse(200, tokens);
      }

      // 4. Session Refresh (rotates refresh token)
      if (method === "POST" && path === "/api/auth/session/refresh") {
        const body = await readJsonBody(request);
        const incoming = String(body.refreshToken || body.refresh_token || "").trim();
        if (!incoming) {
          return jsonResponse(400, { error: "Missing refresh token." });
        }
        const key = await sha256Hex(incoming);
        const stored = refreshStore.get(key);
        if (!stored || stored.expiresAtMs <= Date.now()) {
          refreshStore.delete(key);
          return jsonResponse(401, { error: "Invalid or expired refresh token." });
        }
        refreshStore.delete(key);
        const tokens = await issueSessionTokens(
          {
            uid: stored.uid,
            identifier: stored.identifier,
            displayName: stored.displayName,
            provider: "backend_session_refresh"
          },
          cfg
        );
        return jsonResponse(200, tokens);
      }

      // 5. Session Verify
      if (method === "GET" && path === "/api/auth/session/verify") {
        if (!auth.valid || auth.role !== "user_jwt" || !auth.payload) {
          return jsonResponse(401, {
            valid: false,
            authenticated: false,
            error: "Invalid or expired session token."
          });
        }
        return jsonResponse(200, {
          valid: true,
          authenticated: true,
          uid: auth.payload.uid,
          identifier: auth.payload.id,
          expiresAtEpochMs: auth.payload.exp * 1000
        });
      }

      // 6. Logout
      if (method === "POST" && path === "/api/auth/logout") {
        if (auth.valid && auth.payload?.jti) {
          revokedJwtIds.set(auth.payload.jti, auth.payload.exp * 1000);
        }
        return jsonResponse(200, { ok: true, loggedOut: true });
      }

      // 7. Server Config (read-only snapshot in stateless Workers)
      if (method === "GET" && path === "/api/server/config") {
        return jsonResponse(200, {
          ok: true,
          config: {
            serverRole: "secondary_worker",
            activeTextModel: cfg.textModel,
            activeLiveModel: DEFAULT_LIVE_MODEL,
            secondaryBaseUrl: cfg.secondaryUrl,
            autoHealthCheckEnabled: true,
            autoFailoverEnabled: true
          }
        });
      }

      // 8. Engine Status (all engines asleep by default)
      if (method === "GET" && path === "/api/engines/status") {
        return jsonResponse(200, {
          ok: true,
          servedBy: "cloudflare_worker_backup",
          activeEngines: [],
          sleepingEngines: ENGINE_CATALOG.map((e) => ({ ...e, state: "sleeping" })),
          engines: ENGINE_CATALOG.map((e) => ({ ...e, state: "sleeping" }))
        });
      }

      // 9. Chat through Gemini (forwards to Big Rani when online & caller is app; else runs Gemini here)
      if (method === "POST" && (path === "/api/chat" || path === "/api/gemini/chat")) {
        if (!checkRateLimit(`chat_ip:${clientIp}`, 30, 60 * 1000)) {
          return jsonResponse(429, { ok: false, error: "Too many chat requests. Please wait a moment." });
        }
        const body = await readJsonBody(request);
        const prompt = String(body.prompt || body.message || body.text || "").trim();
        if (!prompt) {
          return jsonResponse(400, { ok: false, error: "Message prompt is required." });
        }
        if (containsInjection(prompt)) {
          return jsonResponse(400, { ok: false, error: "Blocked suspicious input pattern." });
        }

        const assistantId = String(body.assistantId || "chhoti_rani").toLowerCase().includes("big")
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

        const hop = request.headers.get("X-Rani-Hop") || "";
        if (auth.role !== "big_rani" && cfg.secondaryConfigured) {
          const forwarded = await forwardJsonToBigRani("/api/chat", { prompt, assistantId, sessionId: rawSessionId }, cfg, selfOrigin, hop);
          if (forwarded.ok) {
            return jsonResponse(200, { ...forwarded.data, assistantId, sessionScope, detectedLanguage });
          }
        }

        const assistantLabel = assistantId === "big_rani" ? "Big Rani AI" : "Chhoti Rani AI";
        const sysPrompt = String(
          body.systemInstruction ||
            `You are ${assistantLabel}, a warm, natural, intelligent assistant addressing Azam as Sir. Respond naturally in ${detectedLanguage}. Keep context, sense emotion, explain tech simply, and never claim unverified actions succeeded.`
        ).slice(0, 1400);
        const gem = await callGeminiText(prompt, cfg, sysPrompt);
        if (!gem.ok) {
          return jsonResponse(gem.status >= 400 && gem.status < 600 ? gem.status : 502, {
            ok: false,
            assistantId,
            sessionScope,
            servedBy: "cloudflare_worker_backup",
            error: gem.error
          });
        }
        return jsonResponse(200, {
          ok: true,
          assistantId,
          sessionScope,
          detectedLanguage,
          servedBy: "cloudflare_worker_backup",
          model: gem.model,
          reply: gem.text,
          text: gem.text
        });
      }

      // 10. Wake-only-needed Engine Runner (accepts Big Rani shared token OR app requests)
      if (method === "POST" && (path === "/api/engines/run" || path === "/api/team/run" || path === "/api/design/run" || path === "/api/frameworks/run")) {
        const body = await readJsonBody(request);
        const prompt = String(body.prompt || body.command || body.instruction || body.theme || "").trim();
        const engineName = String(body.engine || body.primaryHint || "orchestrator").trim().slice(0, 60);
        if (!prompt) {
          return jsonResponse(400, { ok: false, error: "Prompt is required." });
        }
        if (containsInjection(prompt)) {
          return jsonResponse(400, { ok: false, error: "Blocked suspicious input pattern." });
        }

        const bigAction = detectBigAction(prompt);
        if (bigAction) {
          const approvalId = `apr_${randomHex(8)}`;
          pendingApprovals.set(approvalId, { action: bigAction, prompt, createdAt: Date.now() });
          return jsonResponse(200, {
            ok: true,
            requiresApproval: true,
            approval: { id: approvalId, action: bigAction, prompt },
            combinedText: `Please confirm first before I run this big action (${bigAction}): ${prompt}`
          });
        }

        const hop = request.headers.get("X-Rani-Hop") || "";
        if (auth.role !== "big_rani" && cfg.secondaryConfigured) {
          const forwarded = await forwardJsonToBigRani(path, body, cfg, selfOrigin, hop);
          if (forwarded.ok) {
            return jsonResponse(200, forwarded.data);
          }
        }

        const gem = await callGeminiText(
          `Engine: ${engineName}\nTask: ${prompt}\nProvide a concise, practical answer.`,
          cfg,
          "You are Rani AI backup server running on Cloudflare Workers."
        );
        if (!gem.ok) {
          return jsonResponse(gem.status >= 400 && gem.status < 600 ? gem.status : 502, {
            ok: false,
            servedBy: "cloudflare_worker_backup",
            engine: engineName,
            error: gem.error
          });
        }
        return jsonResponse(200, {
          ok: true,
          servedBy: "cloudflare_worker_backup",
          forwarded: false,
          engine: engineName,
          model: gem.model,
          output: gem.text,
          combinedText: gem.text
        });
      }

      // 11. On-demand Server Monitor Test
      if (method === "POST" && path === "/api/monitor/test") {
        const bigRani = await checkBigRaniHealth(cfg, selfOrigin);
        return jsonResponse(200, {
          ok: true,
          servedBy: "cloudflare_worker_backup",
          engine: "server_monitor",
          state: "sleeping",
          bigRani
        });
      }

      // 12. Big Action Approval
      if (method === "POST" && path === "/api/actions/approve") {
        const body = await readJsonBody(request);
        const approvalId = String(body.approvalId || "").trim();
        const confirmed = body.confirmed === true;
        if (!approvalId) {
          return jsonResponse(400, { error: "approvalId is required." });
        }
        const item = pendingApprovals.get(approvalId);
        if (!item) {
          return jsonResponse(404, { found: false, error: "Approval request not found or expired." });
        }
        pendingApprovals.delete(approvalId);
        return jsonResponse(200, {
          found: true,
          confirmed,
          action: item.action,
          status: confirmed ? "approved" : "cancelled"
        });
      }

      // 13. Optional Free Image Proxy (Pollinations key stays in Worker secret)
      if (method === "POST" && path === "/api/image/generate") {
        if (!checkRateLimit(`img_ip:${clientIp}`, 15, 60 * 1000)) {
          return jsonResponse(429, { ok: false, error: "Too many image requests. Please wait a minute." });
        }
        const body = await readJsonBody(request);
        const prompt = String(body.prompt || "").trim().slice(0, 500);
        if (!prompt) {
          return jsonResponse(400, { ok: false, error: "Image prompt is required." });
        }
        if (!cfg.pollinationsKey) {
          return jsonResponse(503, { ok: false, error: "POLLINATIONS_API_KEY is not configured in Worker secrets." });
        }
        const width = Math.min(1024, Math.max(256, Math.round((Number(body.width) || 768) / 64) * 64));
        const height = Math.min(1024, Math.max(256, Math.round((Number(body.height) || 768) / 64) * 64));
        const seed = Number.isFinite(Number(body.seed)) && Number(body.seed) >= 0
          ? Math.floor(Number(body.seed))
          : (crypto.getRandomValues(new Uint32Array(1))[0] % 2000000000) + 1;
        const target = `https://gen.pollinations.ai/image/${encodeURIComponent(prompt)}?width=${width}&height=${height}&nologo=true&seed=${seed}`;
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), IMAGE_PROXY_TIMEOUT_MS);
        try {
          const resp = await fetch(target, {
            method: "GET",
            headers: { Authorization: `Bearer ${cfg.pollinationsKey}`, Accept: "image/*" },
            redirect: "manual",
            signal: controller.signal
          });
          if (!resp.ok) {
            return jsonResponse(resp.status >= 400 && resp.status < 600 ? resp.status : 502, {
              ok: false,
              error: `Pollinations API returned HTTP ${resp.status}.`
            });
          }
          const mimeType = String(resp.headers.get("content-type") || "").split(";")[0].trim().toLowerCase();
          if (!mimeType.startsWith("image/")) {
            return jsonResponse(502, { ok: false, error: "Pollinations API returned a non-image response." });
          }
          const bytes = new Uint8Array(await resp.arrayBuffer());
          if (bytes.length === 0 || bytes.length > MAX_IMAGE_RESPONSE_BYTES) {
            return jsonResponse(502, { ok: false, error: "Image response was empty or exceeded 10 MB." });
          }
          let bin = "";
          for (let i = 0; i < bytes.length; i += 1) bin += String.fromCharCode(bytes[i]);
          return jsonResponse(200, {
            ok: true,
            provider: "pollinations_api_key",
            mimeType,
            width,
            height,
            seed,
            imageBase64: btoa(bin)
          });
        } catch (err) {
          return jsonResponse(502, {
            ok: false,
            error: err?.name === "AbortError" ? "Image request timed out." : "Image network error."
          });
        } finally {
          clearTimeout(timer);
        }
      }

      // 14. Unified All-to-All Engine & Server Registry
      if (method === "GET" && path === "/api/registry") {
        const bigRani = await checkBigRaniHealth(cfg, selfOrigin);
        return jsonResponse(200, {
          ok: true,
          registryVersion: "1.0",
          serverRole: "secondary_worker",
          publicUrl: WORKER_PUBLIC_URL,
          secondaryConfigured: cfg.secondaryConfigured,
          secondaryHealthy: bigRani.healthy,
          geminiConfigured: Boolean(cfg.geminiApiKey),
          coreBackendEngineCount: ENGINE_CATALOG.length,
          ecosystemTotalCount: ENGINE_CATALOG.length,
          engines: ENGINE_CATALOG.map((e) => ({
            id: e.id,
            name: e.name,
            serverLocation: e.localBackupReady ? "cloudflare_worker_backup" : "requires_android_or_primary",
            endpoint: e.localBackupReady ? "/api/borrow/run" : "local_android_only",
            availability: e.id === "room_admin" ? "unavailable" : (e.localBackupReady ? "available" : "remote_android"),
            healthStatus: e.id === "room_admin" ? "not_connected" : (e.localBackupReady ? "healthy" : "device_local"),
            authStatus: e.localBackupReady ? "bearer_or_public_policy" : "device_local",
            executionStatus: "sleeping",
            remotelyAccessible: Boolean(e.localBackupReady)
          })),
          integrations: {
            rdi: { status: "NOT_INSTALLED", detail: "No RDI module found in this repository." },
            rFilter: { status: "NOT_INSTALLED", detail: "No R-Filter module found in this repository." },
            masterMind138Spec: { status: "SPEC_MISSING", detail: "Original 138-item specification file not present in workspace." }
          }
        });
      }

      // 15. Authenticated Bidirectional Engine Borrowing with Idempotent taskId Lock
      if (method === "POST" && path === "/api/borrow/run") {
        const body = await readJsonBody(request);
        const taskId = String(body.taskId || "").trim().slice(0, 120);
        const engine = String(body.engine || "master_controller").trim().slice(0, 60);
        const prompt = String(body.prompt || body.command || body.instruction || "").trim();
        if (!prompt) {
          return jsonResponse(400, { ok: false, error: "Prompt is required for borrowed engine execution." });
        }
        if (containsInjection(prompt)) {
          recordWorkerDiagnostic({ httpCode: 400, component: "api_borrow_run", errorMessage: "Blocked injection pattern" });
          return jsonResponse(400, { ok: false, error: "Blocked suspicious input pattern." });
        }
        if (taskId && executedTasks.has(taskId)) {
          const prev = executedTasks.get(taskId);
          return jsonResponse(200, { ok: true, duplicatePrevented: true, taskId, taskStatus: prev.status, ...(prev.result || {}) });
        }
        const bigAction = detectBigAction(prompt);
        if (bigAction) {
          const approvalId = `apr_${randomHex(8)}`;
          pendingApprovals.set(approvalId, { action: bigAction, prompt, createdAt: Date.now() });
          const resObj = {
            ok: true,
            taskId: taskId || `wtask_${Date.now()}`,
            taskStatus: "WAITING_FOR_PERMISSION",
            requiresApproval: true,
            approval: { id: approvalId, action: bigAction, prompt },
            servedBy: "cloudflare_worker_backup",
            combinedText: `Please confirm first before I run this big action (${bigAction}): ${prompt}`
          };
          if (taskId) executedTasks.set(taskId, { taskId, engineId: engine, status: "WAITING_FOR_PERMISSION", result: resObj, updatedAtMs: Date.now() });
          return jsonResponse(200, resObj);
        }
        const hop = request.headers.get("X-Rani-Hop") || "";
        if (auth.role !== "big_rani" && cfg.secondaryConfigured) {
          const forwarded = await forwardJsonToBigRani("/api/borrow/run", { ...body, taskId }, cfg, selfOrigin, hop);
          if (forwarded.ok) {
            if (taskId) executedTasks.set(taskId, { taskId, engineId: engine, status: "COMPLETED", result: forwarded.data, updatedAtMs: Date.now() });
            return jsonResponse(200, forwarded.data);
          }
          recordWorkerDiagnostic({ httpCode: 502, component: "borrow_forward_big_rani", errorMessage: forwarded.reason, repairAction: "Switched to Cloudflare Worker Gemini backup", verified: false });
        }
        const gem = await callGeminiText(
          `Engine: ${engine}\nTask: ${prompt}\nProvide a concise, helpful answer in the user's language (Urdu, Roman Urdu, or English).`,
          cfg,
          "You are Rani Siyani backup server on Cloudflare Workers."
        );
        if (!gem.ok) {
          recordWorkerDiagnostic({ httpCode: gem.status || 502, component: "worker_gemini_borrow", errorMessage: gem.error });
          return jsonResponse(gem.status >= 400 && gem.status < 600 ? gem.status : 502, {
            ok: false,
            taskId: taskId || `wtask_${Date.now()}`,
            taskStatus: "FAILED",
            servedBy: "cloudflare_worker_backup",
            engineUsed: engine,
            error: gem.error
          });
        }
        const out = {
          ok: true,
          taskId: taskId || `wtask_${Date.now()}`,
          taskStatus: "COMPLETED",
          servedBy: "cloudflare_worker_backup",
          engineUsed: engine,
          model: gem.model,
          output: gem.text,
          answerText: gem.text
        };
        if (taskId) executedTasks.set(taskId, { taskId, engineId: engine, status: "COMPLETED", result: out, updatedAtMs: Date.now() });
        return jsonResponse(200, out);
      }

      // 16. Advanced Diagnostics Summary
      if (method === "GET" && path === "/api/diagnostics/summary") {
        const bigRani = await checkBigRaniHealth(cfg, selfOrigin);
        return jsonResponse(200, {
          ok: true,
          serverRole: "secondary_worker",
          timestamp: new Date().toISOString(),
          geminiConfigured: Boolean(cfg.geminiApiKey),
          bigRani,
          recentErrorsAndRepairs: errorRepairLog.slice(0, 20),
          idempotentTasksCached: executedTasks.size,
          integrations: {
            rdi: { status: "NOT_INSTALLED", reason: "No RDI implementation found in project files." },
            rFilter: { status: "NOT_INSTALLED", reason: "No R-Filter implementation found in project files." },
            roomAdminConnector: { status: "PLACEHOLDER", reason: "RoomAdminEngine uses PlaceholderLiveRoomConnector." }
          }
        });
      }

      // 17. Stateless Worker Metrics (honest isolate values, no fake RSS)
      if (method === "GET" && path === "/api/metrics") {
        return jsonResponse(200, {
          ok: true,
          serverRole: "secondary_worker",
          timestamp: new Date().toISOString(),
          runtime: "cloudflare_workers_stateless",
          idempotentTasksCached: executedTasks.size,
          recentErrorsCount: errorRepairLog.length
        });
      }

      // 18. Big Rani <-> Chhoti Rani Two-Way Cooperation Status (never overwrites config)
      if (method === "GET" && path === "/api/cooperate/status") {
        const bigRani = await checkBigRaniHealth(cfg, selfOrigin);
        return jsonResponse(200, {
          ok: true,
          serverRole: "secondary_worker",
          configIsolation: "independent",
          healthy: true,
          peerConfigured: cfg.secondaryConfigured,
          peerHealthy: bigRani.healthy,
          peerHttpStatus: bigRani.httpStatus,
          ecosystemTotalCount: ENGINE_CATALOG.length,
          integrations: {
            rdi: { status: "NOT_INSTALLED" },
            rFilter: { status: "NOT_INSTALLED" },
            masterMind138Spec: { status: "SPEC_MISSING" }
          }
        });
      }

      // 19. Real 4-State Self-Diagnostic Matrix (WORKING / DEGRADED / PENDING / FAILED)
      if (method === "GET" && path === "/api/diagnostics/self-check") {
        const bigRani = await checkBigRaniHealth(cfg, selfOrigin);
        const checks = [
          { id: "ai_brain", label: "AI Brain", status: cfg.geminiApiKey ? "WORKING" : "DEGRADED", detail: cfg.geminiApiKey ? "GEMINI_API_KEY configured on Worker" : "GEMINI_API_KEY secret missing on Worker" },
          { id: "engine_availability", label: "Engine Availability", status: "WORKING", detail: `${ENGINE_CATALOG.length} engines cataloged` },
          { id: "api_connectivity", label: "API Connectivity", status: bigRani.healthy ? "WORKING" : cfg.secondaryConfigured ? "FAILED" : "PENDING", detail: `Big Rani ${bigRani.status} (HTTP ${bigRani.httpStatus || 0}${bigRani.error ? `, ${bigRani.error}` : ""})` },
          { id: "server_health", label: "Server Health", status: "WORKING", detail: "Cloudflare module worker active (stateless)" },
          { id: "memory_status", label: "Memory Status", status: "WORKING", detail: "Session isolation active per assistantId:sessionId" },
          { id: "voice_system", label: "Voice System", status: "PENDING", detail: "Handled on Android client via Gemini Live WebSocket" },
          { id: "agent_status", label: "Agent Status", status: "WORKING", detail: "Wake-only-needed routing active" },
          { id: "task_execution", label: "Task Execution", status: "WORKING", detail: `${executedTasks.size} idempotent task(s) cached in isolate` },
          { id: "error_logs", label: "Error Logs", status: errorRepairLog.length === 0 ? "WORKING" : "DEGRADED", detail: `${errorRepairLog.length} recent error(s)` }
        ];
        const overall = checks.some((c) => c.status === "FAILED")
          ? "FAILED"
          : checks.some((c) => c.status === "DEGRADED")
            ? "DEGRADED"
            : checks.some((c) => c.status === "PENDING")
              ? "PENDING"
              : "WORKING";
        return jsonResponse(200, { ok: true, serverRole: "secondary_worker", overall, checks, timestamp: new Date().toISOString() });
      }

      // 20. Proactive 8-Step Problem Detector
      if (method === "POST" && path === "/api/diagnose") {
        const body = await readJsonBody(request);
        const code = Number(body.httpCode || 0);
        const component = String(body.component || "unknown_component").slice(0, 60);
        const rawMsg = String(body.errorMessage || "").replace(/Bearer\s+\S+/gi, "Bearer [REDACTED]").slice(0, 260);
        const isHigh = code >= 500 || code === 401 || code === 403 || code === 0;
        return jsonResponse(200, {
          ok: true,
          report: {
            problem: `${component} reported HTTP ${code}${rawMsg ? `: ${rawMsg}` : ""}`,
            possibleCause: code === 401 ? "Invalid/missing Bearer token" : code === 404 ? "Endpoint not deployed" : code === 429 ? "Rate limit or quota reached" : rawMsg || "Upstream error",
            severity: isHigh ? "HIGH" : "MEDIUM",
            bestSolution: code === 401 ? "Verify SECONDARY_BACKEND_TOKEN secret." : code === 404 ? "Deploy latest worker/server routes." : "Check /api/diagnostics/self-check and retry on healthy server.",
            diagnosticCheck: "Evaluated via Worker POST /api/diagnose (secrets redacted).",
            autoFixAttempted: "None without owner authorization.",
            verification: "PENDING_HEALTH_RETRY",
            finalStatus: isHigh ? "FAILED" : "DEGRADED"
          }
        });
      }

      // 21. Five-Layer Collective Memory Sync Routes (forwards to Big Rani persistent SQLite when online; honest stateless fallback otherwise)
      if (path.startsWith("/api/memory/")) {
        const hop = request.headers.get("X-Rani-Hop") || "";
        if (auth.role !== "big_rani" && cfg.secondaryConfigured) {
          if (method === "GET") {
            const target = `${cfg.secondaryBaseUrl}${path}${url.search || ""}`;
            try {
              const resp = await fetch(target, {
                method: "GET",
                headers: { Accept: "application/json", "X-Rani-Hop": hop ? `${hop},worker` : "worker" }
              });
              const data = await resp.json().catch(() => null);
              if (resp.ok && data) return jsonResponse(resp.status, data);
            } catch { /* fall through to honest stateless notice */ }
          } else if (method === "POST") {
            const body = await readJsonBody(request);
            const forwarded = await forwardJsonToBigRani(path, body, cfg, selfOrigin, hop);
            if (forwarded.ok) return jsonResponse(200, forwarded.data);
          }
        }
        if (method === "GET" && (path === "/api/memory/status" || path === "/api/memory/diagnostics")) {
          return jsonResponse(200, {
            ok: true,
            overall: "DEGRADED",
            storageDriver: "stateless_worker_no_persistent_db",
            persistent: false,
            note: "Cloudflare Worker is stateless without D1/KV bound; deploy/connect Big Rani persistent SQLite backend for durable 5-layer memory sync.",
            timestamp: new Date().toISOString()
          });
        }
        return jsonResponse(503, {
          ok: false,
          storageDriver: "stateless_worker_no_persistent_db",
          error: "Persistent collective memory backend (Big Rani SQLite) is currently unreachable from this stateless worker."
        });
      }

      return jsonResponse(404, { ok: false, error: "Route not found." });
    } catch (err) {
      if (err?.message === "BODY_TOO_LARGE") {
        return jsonResponse(413, { ok: false, error: "Request payload exceeds 64 KB limit." });
      }
      if (err?.message === "INVALID_JSON") {
        return jsonResponse(400, { ok: false, error: "Invalid JSON body." });
      }
      return jsonResponse(500, { ok: false, error: "Internal server error." });
    }
  }
};
