"use strict";

const { test, before, after } = require("node:test");
const assert = require("node:assert/strict");

// Enable OTP exposure ONLY inside local automated tests (NODE_ENV=test).
process.env.NODE_ENV = "test";
process.env.DEV_EXPOSE_OTP = "true";
process.env.JWT_SECRET = "test-only-random-secret-value-at-least-32-chars";
process.env.OTP_PEPPER = "test-only-otp-pepper-value-at-least-32-chars";

const { server, teamOrchestrator } = require("../server");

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
      activeTextModel: "models/gemini-3.5-flash-lite",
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

test("team orchestrator uses models/gemini-3.5-flash-lite, runs sub-tasks in parallel, keeps engines sleeping, and reports stats", async () => {
  const cfgRes = await requestJson("GET", "/api/server/config");
  assert.equal(cfgRes.status, 200);
  assert.equal(cfgRes.json.config.activeTextModel, "models/gemini-3.5-flash-lite");

  const runRes = await requestJson("POST", "/api/team/run", {
    body: { prompt: "check code bug and write a summary report and check server health" }
  });
  assert.equal(runRes.status, 200);
  assert.equal(runRes.json.ok, true);
  assert.equal(runRes.json.coreModel, "models/gemini-3.5-flash-lite");
  assert.equal(runRes.json.subTasksTotal, 3);
  assert.equal(runRes.json.subTasksDone, 3);
  assert.equal(runRes.json.subTasksFailed, 0);
  assert.ok(runRes.json.combinedSummary.includes("Team Report"));
  assert.ok(runRes.json.spokenSummary.length > 0);

  const healthAfter = await requestJson("GET", "/api/health");
  assert.deepEqual(healthAfter.json.activeEngines, []);
  assert.equal(healthAfter.json.sleepingEnginesCount, 20);

  const statsRes = await requestJson("GET", "/api/team/stats");
  assert.equal(statsRes.status, 200);
  assert.equal(statsRes.json.coreModel, "models/gemini-3.5-flash-lite");
  assert.ok(statsRes.json.engineStats.length >= 2);
});

test("team orchestrator auto-switches on error/timeout and penalizes stalled engines", async () => {
  const res = await teamOrchestrator.runTeamTask({
    prompt: "fix api bug",
    timeoutMs: 120,
    subTasks: [
      { id: "t1", title: "Task 1", subPrompt: "fix api bug", preferredEngine: "code_agent", backupEngines: ["automation", "master_controller"] },
      { id: "t2", title: "Task 2", subPrompt: "write summary", preferredEngine: "docs_coach", backupEngines: ["memory"] }
    ],
    customExecutor: async (engineId) => {
      if (engineId === "code_agent") {
        throw new Error("Simulated code_agent crash");
      }
      if (engineId === "docs_coach") {
        await new Promise((r) => setTimeout(r, 260)); // Exceeds 120ms timeout -> stall!
        return { ok: true, engineUsed: "docs_coach", answerText: "too late" };
      }
      return { ok: true, engineUsed: engineId, answerText: `Handled cleanly by ${engineId}` };
    }
  });

  assert.equal(res.ok, true);
  assert.equal(res.subTasksDone, 2);
  assert.equal(res.subTasksFailed, 0);
  assert.equal(res.failoverCount, 2);
  assert.ok(res.errors.some((e) => e.includes("Simulated code_agent crash")));
  assert.ok(res.errors.some((e) => e.includes("timeout")));
  assert.ok(res.switchovers.length === 2);

  // Subsequent selection automatically prefers healthier backup over failed code_agent
  const order = teamOrchestrator.selectBestEngineOrder("code_agent", ["automation"]);
  assert.notEqual(order[0], "code_agent");

  // Big-action gate still blocks dangerous commands before spawning team workers
  const gatedTeam = await requestJson("POST", "/api/team/run", {
    body: { prompt: "please shutdown server and send money" }
  });
  assert.equal(gatedTeam.status, 200);
  assert.equal(gatedTeam.json.requiresApproval, true);
});

test("Google ADK runs gift design smoke test and all 4 design agents in parallel, then sleeps them", async () => {
  const statusRes = await requestJson("GET", "/api/frameworks/status");
  assert.equal(statusRes.status, 200);
  assert.equal(statusRes.json.coreModel, "models/gemini-3.5-flash-lite");
  assert.equal(statusRes.json.designAgents.length, 4);
  assert.ok(statusRes.json.designAgents.every((a) => a.state === "sleeping"));

  // Real small test task: create a live room gift design
  const giftRes = await requestJson("POST", "/api/design/run", {
    body: { prompt: "Royal Golden Crown Gift for live room" }
  });
  assert.equal(giftRes.status, 200);
  assert.equal(giftRes.json.ok, true);
  assert.equal(giftRes.json.frameworkUsed, "google_adk");
  assert.equal(giftRes.json.coreModel, "models/gemini-3.5-flash-lite");
  assert.equal(giftRes.json.agentsSleepingAfter, true);
  assert.ok(giftRes.json.designs.some((d) => d.agentId === "gift_agent"));
  assert.ok(giftRes.json.designs[0].copyText.length > 40);

  // Full 4-agent parallel kit (Designer, Gift, Frame, Entry)
  const fullRes = await requestJson("POST", "/api/design/run", {
    body: { prompt: "complete full kit for Midnight Neon Live Room" }
  });
  assert.equal(fullRes.status, 200);
  assert.equal(fullRes.json.designs.length, 4);
  const ids = fullRes.json.designs.map((d) => d.agentId).sort();
  assert.deepEqual(ids, ["designer_agent", "entry_agent", "frame_agent", "gift_agent"]);
});

test("tri-framework router auto-switches on failure and LangGraph resumes from saved checkpoint", async () => {
  // Auto-failover: simulate google_adk failure -> router automatically switches to backup framework
  const failoverRes = await requestJson("POST", "/api/frameworks/run", {
    body: {
      prompt: "Create a golden diamond gift",
      preferredFramework: "google_adk",
      simulateFailureFor: "google_adk"
    }
  });
  assert.equal(failoverRes.status, 200);
  assert.equal(failoverRes.json.ok, true);
  assert.equal(failoverRes.json.usedFailover, true);
  assert.notEqual(failoverRes.json.frameworkUsed, "google_adk");
  assert.ok(failoverRes.json.switchoverNote.includes("google_adk"));

  // LangGraph interrupt + checkpoint + resume on same threadId
  const threadId = `test_resume_${Date.now()}`;
  const interruptedRes = await requestJson("POST", "/api/frameworks/run", {
    body: {
      prompt: "Design VIP frame checkpoint workflow",
      preferredFramework: "langgraph",
      threadId,
      simulateInterruptAtStep: "execute_agents"
    }
  });
  // Router catches langgraph interrupt and fails over cleanly, while checkpoint is preserved
  assert.equal(interruptedRes.status, 200);
  const cpRes = await requestJson("GET", "/api/langgraph/checkpoints");
  assert.equal(cpRes.status, 200);
  assert.ok(cpRes.json.checkpoints.some((c) => c.threadId === threadId && c.lastNode === "parse_plan"));

  // Resume directly on LangGraph with the same threadId -> completes from checkpoint
  const resumedRes = await requestJson("POST", "/api/frameworks/run", {
    body: {
      prompt: "Design VIP frame checkpoint workflow",
      preferredFramework: "langgraph",
      threadId
    }
  });
  assert.equal(resumedRes.status, 200);
  assert.equal(resumedRes.json.frameworkUsed, "langgraph");
  assert.equal(resumedRes.json.resumedFromNode, "parse_plan");
  assert.equal(resumedRes.json.checkpointSaved, true);
});

test("model update triggers auto-redeploy report and /api/server/redeploy works", async () => {
  const changeRes = await requestJson("POST", "/api/server/config", {
    body: { activeTextModel: "models/gemini-3.5-flash-lite-canary" }
  });
  assert.equal(changeRes.status, 200);
  assert.equal(changeRes.json.modelChanged, true);
  assert.ok(changeRes.json.autoRedeploy);
  assert.equal(changeRes.json.autoRedeploy.model, "models/gemini-3.5-flash-lite-canary");
  assert.ok(Array.isArray(changeRes.json.autoRedeploy.services));
  assert.ok(changeRes.json.autoRedeploy.services.length >= 3);

  // Restore primary model
  const restoreRes = await requestJson("POST", "/api/server/config", {
    body: { activeTextModel: "models/gemini-3.5-flash-lite" }
  });
  assert.equal(restoreRes.status, 200);
  assert.equal(restoreRes.json.modelChanged, true);

  // Manual redeploy endpoint and status readback
  const redeployRes = await requestJson("POST", "/api/server/redeploy", {
    body: { reason: "test_verification", model: "models/gemini-3.5-flash-lite" }
  });
  assert.equal(redeployRes.status, 200);
  assert.equal(redeployRes.json.ok, true);
  assert.ok(redeployRes.json.autoRedeploy);

  const historyRes = await requestJson("GET", "/api/server/redeploy");
  assert.equal(historyRes.status, 200);
  assert.equal(historyRes.json.ok, true);
  assert.ok(historyRes.json.lastRedeployReport);
});
