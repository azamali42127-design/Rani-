"use strict";

const { test, before, after } = require("node:test");
const assert = require("node:assert/strict");

const FAKE_ENV_TOKEN = "unit-test-secondary-bearer-token-do-not-leak";
const SECONDARY_URL = "https://muhammad-azam-production.up.railway.app";

process.env.NODE_ENV = "test";
process.env.JWT_SECRET = "test-only-random-secret-value-at-least-32-chars";
process.env.OTP_PEPPER = "test-only-otp-pepper-value-at-least-32-chars";
process.env.SECONDARY_BACKEND_URL = SECONDARY_URL;
process.env.SECONDARY_BACKEND_TOKEN = FAKE_ENV_TOKEN;
process.env.SECONDARY_HEALTH_INTERVAL_MS = "180000";

const {
  server,
  validateHttpsPublicUrl,
  normalizeEnvHttpsUrl,
  checkSecondaryHealth,
  forwardEngineTaskToSecondary
} = require("../server");

let baseUrl = "";

before(async () => {
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address();
  baseUrl = `http://127.0.0.1:${addr.port}`;
});

after(async () => {
  await new Promise((resolve) => server.close(resolve));
});

test("secondaryConfigured is true, token is never leaked, and Railway ok schema marks healthy", async () => {
  const seenRequests = [];
  const mockFetch = async (url, opts) => {
    seenRequests.push({ url, headers: opts?.headers || {} });
    return new Response(
      JSON.stringify({
        status: "ok",
        app: "RANI AI",
        masterMind: "online",
        geminiConfigured: false,
        timestamp: "2026-12-20T18:00:00.000Z"
      }),
      { status: 200, headers: { "Content-Type": "application/json" } }
    );
  };

  const snap = await checkSecondaryHealth(mockFetch);
  assert.equal(snap.configured, true);
  assert.equal(snap.tokenConfigured, true);
  assert.equal(snap.healthy, true);
  assert.equal(snap.status, "online");
  assert.equal(snap.masterMind, "online");
  assert.equal(snap.activeRoutingTarget, "bari_rani_railway");
  assert.equal(seenRequests[0].url, `${SECONDARY_URL}/api/health`);
  assert.equal(seenRequests[0].headers.Authorization, `Bearer ${FAKE_ENV_TOKEN}`);

  // Verify JSON health endpoint never exposes secret token value
  const healthRes = await fetch(`${baseUrl}/api/health`, { headers: { Accept: "application/json" } });
  const rawJson = await healthRes.text();
  assert.equal(healthRes.status, 200);
  assert.ok(!rawJson.includes(FAKE_ENV_TOKEN), "secret token must never appear in /api/health JSON");
  const json = JSON.parse(rawJson);
  assert.equal(json.secondaryConfigured, true);
  assert.equal(json.secondaryUrlConfigured, true);
  assert.equal(json.secondaryTokenConfigured, true);
  assert.equal(json.secondaryHealthy, true);
  assert.equal(json.activeRoutingTarget, "bari_rani_railway");
  assert.equal(json.secondaryCheckIntervalSeconds, 180);

  // Verify HTML health page renders status safely without leaking token
  const htmlRes = await fetch(`${baseUrl}/`, { headers: { Accept: "text/html" } });
  const html = await htmlRes.text();
  assert.equal(htmlRes.status, 200);
  assert.match(htmlRes.headers.get("content-type") || "", /text\/html/);
  assert.ok(html.includes("Chhoti Rani (Fly.io) Health"));
  assert.ok(html.includes("Bari Rani (Railway)"));
  assert.ok(html.includes("true"));
  assert.ok(!html.includes(FAKE_ENV_TOKEN), "secret token must never appear in HTML health page");
});

test("POST /api/engines/run forwards when Bari Rani is healthy and falls back locally on 404/503", async () => {
  const realFetch = globalThis.fetch;
  try {
    // 1. Mark Bari Rani healthy
    await checkSecondaryHealth(async () =>
      new Response(JSON.stringify({ status: "ok", masterMind: "online" }), { status: 200 })
    );

    // 2. Successful forward via real HTTP route to Chhoti Rani
    let capturedAuth = "";
    globalThis.fetch = async (url, opts) => {
      if (String(url).startsWith(SECONDARY_URL)) {
        capturedAuth = opts?.headers?.Authorization || "";
        return new Response(
          JSON.stringify({ ok: true, engineUsed: "code_agent", answerText: "Handled by Bari Rani" }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      return realFetch(url, opts);
    };

    const fwdRes = await realFetch(`${baseUrl}/api/engines/run`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ engine: "code_agent", prompt: "Check logs" })
    });
    const fwdJson = await fwdRes.json();
    assert.equal(fwdRes.status, 200);
    assert.equal(fwdJson.servedBy, "bari_rani_railway");
    assert.equal(fwdJson.forwarded, true);
    assert.equal(fwdJson.answerText, "Handled by Bari Rani");
    assert.equal(capturedAuth, `Bearer ${FAKE_ENV_TOKEN}`);

    // 3. Railway returns 404 on /api/engines/run -> Chhoti Rani handles locally
    globalThis.fetch = async (url, opts) => {
      if (String(url).startsWith(SECONDARY_URL)) {
        return new Response(JSON.stringify({ error: "Not found" }), { status: 404 });
      }
      return realFetch(url, opts);
    };

    const fb404Res = await realFetch(`${baseUrl}/api/engines/run`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ engine: "code_agent", prompt: "Run fallback check" })
    });
    const fb404Json = await fb404Res.json();
    assert.equal(fb404Res.status, 200);
    assert.equal(fb404Json.servedBy, "chhoti_rani_local");
    assert.equal(fb404Json.forwarded, false);
    assert.equal(fb404Json.fallbackReason, "secondary_route_http_404");

    // 4. Railway returns 503 -> fallback locally AND secondary marked offline
    const fb503 = await forwardEngineTaskToSecondary(
      { engine: "code_agent", prompt: "Test 503", actionType: "" },
      async () => new Response("down", { status: 503 })
    );
    assert.equal(fb503.ok, false);
    assert.equal(fb503.reason, "secondary_route_http_503");

    const after503Res = await realFetch(`${baseUrl}/api/health`, { headers: { Accept: "application/json" } });
    const after503Json = await after503Res.json();
    assert.equal(after503Json.secondaryHealthy, false);
    assert.equal(after503Json.activeRoutingTarget, "chhoti_rani_local");
  } finally {
    globalThis.fetch = realFetch;
  }
});

test("changing secondaryBaseUrl to another origin never forwards env secret token", async () => {
  const realFetch = globalThis.fetch;
  try {
    const updateRes = await realFetch(`${baseUrl}/api/server/config`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ secondaryBaseUrl: "https://other-backup.example.com" })
    });
    assert.equal(updateRes.status, 200);
    const updateJson = await updateRes.json();
    assert.equal(updateJson.secondaryHealth.urlConfigured, true);
    assert.equal(updateJson.secondaryHealth.tokenConfigured, false);
    assert.equal(updateJson.secondaryHealth.configured, false);

    let sentAuth = null;
    await checkSecondaryHealth(async (_url, opts) => {
      sentAuth = opts?.headers?.Authorization || null;
      return new Response(JSON.stringify({ ok: true }), { status: 200 });
    });
    assert.equal(sentAuth, null);
  } finally {
    globalThis.fetch = realFetch;
  }
});

test("HTML health page escapes special characters and URL validator blocks private hosts", async () => {
  assert.equal(validateHttpsPublicUrl("http://muhammad-azam-production.up.railway.app"), null);
  assert.equal(validateHttpsPublicUrl("https://localhost:8080"), null);
  assert.equal(validateHttpsPublicUrl("https://169.254.169.254/latest/meta-data"), null);
  assert.equal(validateHttpsPublicUrl("https://[fe80::1]/api/health"), null);
  assert.equal(validateHttpsPublicUrl("https://[fc00::1]/api/health"), null);
  assert.equal(
    normalizeEnvHttpsUrl('"muhammad-azam-production.up.railway.app/"'),
    "https://muhammad-azam-production.up.railway.app"
  );
  assert.equal(
    normalizeEnvHttpsUrl(" 'https://muhammad-azam-production.up.railway.app/' "),
    "https://muhammad-azam-production.up.railway.app"
  );
  assert.equal(normalizeEnvHttpsUrl("http://muhammad-azam-production.up.railway.app"), "");
  assert.equal(normalizeEnvHttpsUrl("localhost:8080"), "");

  await checkSecondaryHealth(async () =>
    new Response(JSON.stringify({ status: "<script>alert(1)</script>" }), { status: 200 })
  );
  const htmlRes = await fetch(`${baseUrl}/health`, { headers: { Accept: "text/html" } });
  const html = await htmlRes.text();
  assert.equal(htmlRes.status, 200);
  assert.ok(!html.includes("<script>"), "untrusted values must be HTML-escaped");
});

test("POST /api/image/generate reports clear 503 when POLLINATIONS_API_KEY is unset and never leaks secrets", async () => {
  const healthRes = await fetch(`${baseUrl}/api/health`, { headers: { Accept: "application/json" } });
  const healthJson = await healthRes.json();
  assert.equal(typeof healthJson.pollinationsKeyConfigured, "boolean");

  const emptyPrompt = await fetch(`${baseUrl}/api/image/generate`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ prompt: "   " })
  });
  assert.equal(emptyPrompt.status, 400);

  const res = await fetch(`${baseUrl}/api/image/generate`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ prompt: "cute red cat in garden", width: 512, height: 512 })
  });
  const json = await res.json();
  assert.equal(res.status, 503);
  assert.equal(json.ok, false);
  assert.equal(json.provider, "pollinations_api_key");
  assert.match(json.error, /POLLINATIONS_API_KEY/);
});
