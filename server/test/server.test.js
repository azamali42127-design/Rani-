"use strict";

const { test, before, after } = require("node:test");
const assert = require("node:assert/strict");

// Enable OTP exposure ONLY inside local automated tests (NODE_ENV=test).
process.env.NODE_ENV = "test";
process.env.DEV_EXPOSE_OTP = "true";
process.env.JWT_SECRET = "test-only-random-secret-value-at-least-32-chars";
process.env.OTP_PEPPER = "test-only-otp-pepper-value-at-least-32-chars";

const { server } = require("../server");

let baseUrl = "";

async function requestJson(method, path, { body, token } = {}) {
  const started = Date.now();
  const res = await fetch(`${baseUrl}${path}`, {
    method,
    headers: {
      Accept: "application/json",
      ...(body !== undefined ? { "Content-Type": "application/json" } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    body: body !== undefined ? JSON.stringify(body) : undefined
  });
  const latencyMs = Date.now() - started;
  const json = await res.json();
  assert.ok(latencyMs < 5000, `${method} ${path} took ${latencyMs}ms (must be < 5000ms)`);
  return { status: res.status, json, latencyMs };
}

before(async () => {
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address();
  baseUrl = `http://127.0.0.1:${addr.port}`;
});

after(async () => {
  await new Promise((resolve) => server.close(resolve));
});

test("health route responds <5s with all engines and server_monitor sleeping", async () => {
  const { status, json } = await requestJson("GET", "/api/health");
  assert.equal(status, 200);
  assert.equal(json.ok, true);
  assert.equal(json.status, "healthy");
  assert.equal(json.serverMonitorState, "sleeping");
  assert.deepEqual(json.activeEngines, []);
  assert.equal(json.sleepingEnginesCount, 20);
  assert.equal(json.quotaExhausted, false);
});

test("full OTP send -> verify -> session verify -> refresh -> logout lifecycle", async () => {
  const phone = "+923001234567";
  const sendRes = await requestJson("POST", "/api/auth/otp/send", {
    body: { identifier: phone, channel: "sms" }
  });
  assert.equal(sendRes.status, 200);
  assert.equal(sendRes.json.success, true);
  assert.match(sendRes.json.devTestOtp, /^\d{6}$/);

  // Wrong OTP rejected
  const badVerify = await requestJson("POST", "/api/auth/otp/verify", {
    body: { identifier: phone, otp: "000000", channel: "sms" }
  });
  assert.equal(badVerify.status, 401);

  // Correct OTP issues real JWT + rotating refresh token + Home bypass flags
  const verifyRes = await requestJson("POST", "/api/auth/otp/verify", {
    body: { identifier: phone, otp: sendRes.json.devTestOtp, channel: "sms" }
  });
  assert.equal(verifyRes.status, 200);
  assert.ok(verifyRes.json.jwtToken.split(".").length === 3);
  assert.ok(verifyRes.json.refreshToken.startsWith("rt_"));
  assert.equal(verifyRes.json.isOnboardingComplete, true);
  assert.equal(verifyRes.json.skipExtraScreens, true);

  const jwt = verifyRes.json.jwtToken;
  const rt = verifyRes.json.refreshToken;

  // Verify Bearer token
  const checkRes = await requestJson("GET", "/api/auth/session/verify", { token: jwt });
  assert.equal(checkRes.status, 200);
  assert.equal(checkRes.json.valid, true);

  // Refresh rotates token; old refresh token cannot be reused
  const refreshRes = await requestJson("POST", "/api/auth/session/refresh", {
    body: { refreshToken: rt }
  });
  assert.equal(refreshRes.status, 200);
  assert.ok(refreshRes.json.jwtToken && refreshRes.json.jwtToken !== jwt);
  assert.ok(refreshRes.json.refreshToken && refreshRes.json.refreshToken !== rt);

  const reuseOld = await requestJson("POST", "/api/auth/session/refresh", {
    body: { refreshToken: rt }
  });
  assert.equal(reuseOld.status, 401);

  // Logout revokes JWT
  const logoutRes = await requestJson("POST", "/api/auth/logout", { token: refreshRes.json.jwtToken });
  assert.equal(logoutRes.status, 200);
  assert.equal(logoutRes.json.loggedOut, true);

  const verifyAfterLogout = await requestJson("GET", "/api/auth/session/verify", {
    token: refreshRes.json.jwtToken
  });
  assert.equal(verifyAfterLogout.status, 401);
});

test("server config sync validates HTTPS secondary URL and blocks localhost/http", async () => {
  const rejectHttp = await requestJson("POST", "/api/server/config", {
    body: { secondaryBaseUrl: "http://backup.example.com" }
  });
  assert.equal(rejectHttp.status, 400);

  const rejectLocal = await requestJson("POST", "/api/server/config", {
    body: { secondaryBaseUrl: "https://localhost:8080" }
  });
  assert.equal(rejectLocal.status, 400);

  const saveOk = await requestJson("POST", "/api/server/config", {
    body: {
      activeTextModel: "gemini-4-hydrogen",
      requestTimeoutMs: 5000,
      autoFailoverEnabled: true,
      secondaryBaseUrl: "https://rani-ai-backup.onrender.com/"
    }
  });
  assert.equal(saveOk.status, 200);
  assert.equal(saveOk.json.config.secondaryBaseUrl, "https://rani-ai-backup.onrender.com");

  const readBack = await requestJson("GET", "/api/server/config");
  assert.equal(readBack.status, 200);
  assert.equal(readBack.json.config.secondaryBaseUrl, "https://rani-ai-backup.onrender.com");
});

test("wake-only-needed engines run and sleep back immediately; Server Monitor wakes only on test", async () => {
  const codeRun = await requestJson("POST", "/api/engines/run", {
    body: { engine: "code_agent", prompt: "Inspect runtime and prepare backup" }
  });
  assert.equal(codeRun.status, 200);
  assert.equal(codeRun.json.engineUsed, "code_agent");
  assert.equal(codeRun.json.engineStateAfter, "sleeping");
  assert.ok(codeRun.json.answerText.includes("backup"));

  const statusAfterCode = await requestJson("GET", "/api/engines/status");
  assert.deepEqual(statusAfterCode.json.activeEngines, []);
  assert.equal(statusAfterCode.json.engines.find((e) => e.id === "server_monitor").runs, 0);

  // Explicit Server Monitor test wakes it and shuts it down right after
  const monRes = await requestJson("POST", "/api/monitor/test", { body: {} });
  assert.equal(monRes.status, 200);
  assert.equal(monRes.json.engineUsed, "server_monitor");
  assert.equal(monRes.json.engineStateAfter, "sleeping");
  assert.ok(monRes.json.details.rssMb > 0);

  const statusAfterMon = await requestJson("GET", "/api/engines/status");
  assert.deepEqual(statusAfterMon.json.activeEngines, []);
  assert.equal(statusAfterMon.json.engines.find((e) => e.id === "server_monitor").state, "sleeping");
  assert.equal(statusAfterMon.json.engines.find((e) => e.id === "server_monitor").runs, 1);
});

test("big actions require explicit confirmation while normal actions run automatically", async () => {
  const gated = await requestJson("POST", "/api/engines/run", {
    body: { prompt: "Please shutdown server now" }
  });
  assert.equal(gated.status, 200);
  assert.equal(gated.json.requiresApproval, true);
  assert.ok(gated.json.approval.id.startsWith("appr_"));

  const pkgGated = await requestJson("POST", "/api/engines/run", {
    body: { actionType: "change_packages", prompt: "Update npm packages" }
  });
  assert.equal(pkgGated.status, 200);
  assert.equal(pkgGated.json.requiresApproval, true);

  const cancelRes = await requestJson("POST", "/api/actions/approve", {
    body: { approvalId: gated.json.approval.id, confirmed: false }
  });
  assert.equal(cancelRes.status, 200);
  assert.equal(cancelRes.json.approved, false);

  const confirmRes = await requestJson("POST", "/api/actions/approve", {
    body: { approvalId: pkgGated.json.approval.id, confirmed: true }
  });
  assert.equal(confirmRes.status, 200);
  assert.equal(confirmRes.json.approved, true);
});
