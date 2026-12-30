"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { CollectiveMemorySystem } = require("../collectiveMemory");

function tempDbPath(label) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), `rani-5layer-${label}-`));
  return { dir, dbPath: path.join(dir, "memory.sqlite") };
}

test("All 5 memory systems persist to SQLite across restart, deduplicate, and block secrets", () => {
  const { dir, dbPath } = tempDbPath("persist");
  try {
    const sys1 = new CollectiveMemorySystem({ dbPath });
    assert.equal(sys1.driver, "sqlite_persistent");

    // 1. Block secret before persistence
    const sec = sys1.saveLongTermMemory({
      memoryKey: "api_key",
      content: "api_key=AIzaSySecretKey12345678901234567890",
      approved: true
    });
    assert.equal(sec.ok, false);
    assert.equal(sec.blockedSecret, true);

    // 2. Save approved long-term memory + deduplicate identical retry
    const m1 = sys1.saveLongTermMemory({
      assistantId: "shared",
      memoryKey: "owner_primary_server",
      category: "infrastructure",
      content: "Big Rani main server runs on Railway with persistent SQLite memory",
      approved: true,
      priority: 5
    });
    assert.equal(m1.ok, true);
    assert.equal(m1.deduplicated, false);

    const dup = sys1.saveLongTermMemory({
      assistantId: "shared",
      memoryKey: "owner_primary_server",
      category: "infrastructure",
      content: "Big Rani main server runs on Railway with persistent SQLite memory",
      approved: true
    });
    assert.equal(dup.ok, true);
    assert.equal(dup.deduplicated, true);

    // 3. Real conversation Turn 1 (Roman Urdu) -> remembers context
    const t1 = sys1.runCollectivePipeline({
      assistantId: "chhoti_rani",
      sessionId: "demo_conv",
      prompt: "Salam Rani, mera Railway server check karo"
    });
    assert.equal(t1.ok, true);
    assert.equal(t1.language, "Roman Urdu");
    assert.equal(t1.layers.longTermMatches.length >= 1, true);
    assert.equal(t1.tenStepTrace.length, 10);

    // 4. Real conversation Turn 2 (Problem + back-reference "usko") -> triggers all 5 layers & saves verified lesson
    const t2 = sys1.runCollectivePipeline({
      assistantId: "chhoti_rani",
      sessionId: "demo_conv",
      prompt: "Us Railway server par HTTP 404 aa raha hai, usko diagnose karo aur verify karo",
      saveLessonToLtm: true,
      approveMemory: true,
      verifiedOutcome: true
    });
    assert.equal(t2.ok, true);
    assert.equal(t2.referencedPreviousTurn, true);
    assert.equal(t2.layers.conversationalHistoryCount, 2);
    assert.equal(t2.routing.engine, "server_monitor");
    assert.equal(t2.routing.agent, "diagnostics_specialist");
    assert.equal(t2.layers.reflection.severity, "MEDIUM");
    assert.ok(t2.savedLesson, "Verified lesson should be saved to LTM");

    sys1.close();

    // 5. Reopen brand-new instance from disk -> proves REAL SQLite persistence
    const sys2 = new CollectiveMemorySystem({ dbPath });
    const diag = sys2.getDiagnostics();
    assert.equal(diag.overall, "WORKING");
    assert.equal(diag.counts.ltmActive >= 2, true);
    assert.equal(diag.counts.turns, 2);
    assert.equal(diag.counts.reflections, 2);
    assert.equal(diag.counts.orchestrations, 2);
    sys2.close();
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

test("Conflict detection, safe resolution, and consolidation work honestly without overwriting history", () => {
  const { dir, dbPath } = tempDbPath("conflict");
  try {
    const sys = new CollectiveMemorySystem({ dbPath });
    const base = sys.saveLongTermMemory({
      memoryKey: "preferred_language",
      content: "Owner prefers Roman Urdu responses",
      approved: true
    });
    assert.equal(base.ok, true);

    const conflictSave = sys.saveLongTermMemory({
      memoryKey: "preferred_language",
      content: "Owner prefers English responses only",
      approved: true
    });
    assert.equal(conflictSave.conflictDetected, true);
    assert.ok(conflictSave.conflict);
    assert.equal(sys.getDiagnostics().overall, "DEGRADED");

    const resolved = sys.resolveConflict({ conflictId: conflictSave.conflict.id, decision: "accept_new" });
    assert.equal(resolved.ok, true);
    assert.equal(resolved.resolution, "accepted_new");
    assert.equal(sys.getDiagnostics().overall, "WORKING");

    const active = sys.listLongTermMemories({ includePending: false, query: "preferred" });
    assert.equal(active.length, 1);
    assert.equal(active[0].content, "Owner prefers English responses only");

    const cons = sys.consolidate();
    assert.equal(cons.ok, true);
    assert.equal(cons.deduplicatedLtm, 1);
    sys.close();
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

test("4-language detection and tone adaptation work across Urdu, Roman Urdu, Hindi, and English", () => {
  const { dir, dbPath } = tempDbPath("lang");
  try {
    const sys = new CollectiveMemorySystem({ dbPath });
    const ur = sys.runCollectivePipeline({ assistantId: "big_rani", sessionId: "l1", prompt: "میرا سرور چیک کرو" });
    const hi = sys.runCollectivePipeline({ assistantId: "big_rani", sessionId: "l2", prompt: "मेरा सर्वर चेक करो" });
    const en = sys.runCollectivePipeline({ assistantId: "big_rani", sessionId: "l3", prompt: "Urgent HTTP 500 outage on production server!" });
    assert.equal(ur.language, "Urdu");
    assert.equal(hi.language, "Hindi");
    assert.equal(en.language, "English");
    assert.equal(en.tone, "serious");
    assert.equal(en.layers.reflection.severity, "HIGH");
    sys.close();
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

test("HTTP /api/memory/* endpoints work on server.js and Cloudflare Worker reports honest stateless status", async () => {
  const { server } = require("../server.js");
  await new Promise((res) => server.listen(0, "127.0.0.1", res));
  const { port } = server.address();
  const base = `http://127.0.0.1:${port}`;
  try {
    const s1 = await fetch(`${base}/api/memory/status`);
    const j1 = await s1.json();
    assert.equal(s1.status, 200);
    assert.equal(j1.layers.length, 5);
    assert.equal(j1.persistent, true);

    const bad = await fetch(`${base}/api/memory/ltm`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ content: "password=superSecretPassword99", approved: true })
    });
    assert.equal(bad.status, 422);

    const orch = await fetch(`${base}/api/memory/orchestrate`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        assistantId: "big_rani",
        sessionId: "http_test",
        prompt: "Diagnose HTTP 429 rate limit on backend server",
        saveLessonToLtm: true,
        approveMemory: false
      })
    });
    const jo = await orch.json();
    assert.equal(orch.status, 200);
    assert.equal(jo.tenStepTrace.length, 10);
    assert.equal(jo.routing.engine, "server_monitor");

    const diag = await fetch(`${base}/api/diagnostics/self-check`);
    const jd = await diag.json();
    assert.equal(diag.status, 200);
    const memRow = jd.checks.find((c) => c.id === "memory_status");
    assert.ok(memRow.detail.includes("sqlite_persistent") || memRow.detail.includes("json_file_persistent"));
  } finally {
    server.close();
  }

  // Verify Cloudflare Worker remains pure Web Standard and never fakes persistent DB
  const workerSrc = fs.readFileSync(path.join(__dirname, "..", "worker.js"), "utf8");
  for (const forbidden of ["require(", "process.env", "node:sqlite", "node:fs"]) {
    assert.equal(workerSrc.includes(forbidden), false, `worker.js must not contain ${forbidden}`);
  }
  const workerMod = await import("../worker.js");
  const wr = await workerMod.default.fetch(new Request("https://worker.test/api/memory/status"), {}, {});
  const wj = await wr.json();
  assert.equal(wr.status, 200);
  assert.equal(wj.persistent, false);
  assert.equal(wj.storageDriver, "stateless_worker_no_persistent_db");
});
