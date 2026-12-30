"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { BackendEngineTeamTalkBus } = require("../engineTeamTalk");

test("BackendEngineTeamTalkBus runs collaborative Q&A and sleeps workers after completion", () => {
  const bus = new BackendEngineTeamTalkBus();
  const initial = bus.getSnapshot();
  assert.equal(initial.countBadge, "3 of 10 running");

  const res = bus.runServerCheckDialogue({ prompt: "check the server", serverStatusSummary: "All green" });
  assert.equal(res.ok, true);
  assert.equal(res.requiresApproval, false);
  assert.ok(res.snapshot.messages.some((m) => m.fromId === "self_diagnostic" && m.toId === "memory" && m.kind === "QUESTION"));
  assert.ok(res.snapshot.messages.some((m) => m.fromId === "memory" && m.toId === "self_diagnostic" && m.kind === "ANSWER"));
  assert.ok(res.snapshot.messages.some((m) => m.fromId === "master_mind" && m.kind === "DECISION"));
  assert.equal(res.snapshot.countBadge, "3 of 10 running");
});

test("BackendEngineTeamTalkBus gates big actions and exposes HTTP /api/team-talk routes", async () => {
  const bus = new BackendEngineTeamTalkBus();
  const gated = bus.runServerCheckDialogue({ prompt: "shut down server now" });
  assert.equal(gated.requiresApproval, true);

  const { server } = require("../server.js");
  await new Promise((res) => server.listen(0, "127.0.0.1", res));
  const { port } = server.address();
  const base = `http://127.0.0.1:${port}`;
  try {
    const r1 = await fetch(`${base}/api/team-talk`);
    const j1 = await r1.json();
    assert.equal(r1.status, 200);
    assert.equal(j1.totalCount, 10);

    const r2 = await fetch(`${base}/api/team-talk/run`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ prompt: "check the server" })
    });
    const j2 = await r2.json();
    assert.equal(r2.status, 200);
    assert.equal(j2.requiresApproval, false);
    assert.ok(j2.spoken.includes("Sir"));
  } finally {
    server.close();
  }
});
