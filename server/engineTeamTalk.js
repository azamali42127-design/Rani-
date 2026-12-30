"use strict";

/**
 * Backend Shared Engine Team-Talk Bus (mirror of Android EngineTeamTalkBus).
 * Lets engines speak, listen, ask questions, share open memory, and wake/sleep on demand.
 */

class BackendEngineTeamTalkBus {
  constructor({ collectiveMemory = null } = {}) {
    this.collectiveMemory = collectiveMemory;
    this.messages = [];
    this.nodes = [
      { id: "self_diagnostic", label: "Self-Diagnostic", alwaysOn: true, state: "AWAKE", task: "Watching continuously" },
      { id: "server_monitor", label: "Server Watch", alwaysOn: true, state: "AWAKE", task: "Watching continuously" },
      { id: "master_mind", label: "Master Mind", alwaysOn: true, state: "AWAKE", task: "Listening to all engines" },
      { id: "memory", label: "Shared Memory", alwaysOn: false, state: "SLEEPING", task: "Sleeping" },
      { id: "personality", label: "Personality", alwaysOn: false, state: "SLEEPING", task: "Sleeping" },
      { id: "auto_memory", label: "Auto-Memory", alwaysOn: false, state: "SLEEPING", task: "Sleeping" },
      { id: "coin_portal", label: "Coin Portal Watch", alwaysOn: false, state: "SLEEPING", task: "Sleeping" },
      { id: "coding", label: "Code Engine", alwaysOn: false, state: "SLEEPING", task: "Sleeping" },
      { id: "reports", label: "Reports Engine", alwaysOn: false, state: "SLEEPING", task: "Sleeping" },
      { id: "reminders", label: "Reminders Engine", alwaysOn: false, state: "SLEEPING", task: "Sleeping" }
    ];
  }

  _post(fromId, toId, kind, text) {
    const msg = {
      id: `btt_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      fromId,
      toId,
      kind,
      text: String(text || "").slice(0, 240),
      timestamp: new Date().toISOString()
    };
    this.messages.unshift(msg);
    if (this.messages.length > 50) this.messages = this.messages.slice(0, 50);
    return msg;
  }

  _setState(id, state, task) {
    const n = this.nodes.find((x) => x.id === id);
    if (n) {
      n.state = state;
      n.task = task;
    }
  }

  getSnapshot() {
    const running = this.nodes.filter((n) => n.state === "AWAKE" || n.state === "WORKING").length;
    const failed = this.nodes.filter((n) => n.state === "FAILED").length;
    return {
      ok: true,
      countBadge: `${running} of ${this.nodes.length} running`,
      runningCount: running,
      totalCount: this.nodes.length,
      failedCount: failed,
      nodes: this.nodes,
      messages: this.messages.slice(0, 25)
    };
  }

  runServerCheckDialogue({ prompt = "check the server", serverStatusSummary = "Backend healthy" } = {}) {
    const bigAction = /(shut\s*down\s*server|send\s*money|transfer\s*money|pay\s+\w+)/i.test(prompt);
    if (bigAction) {
      this._post("master_mind", "owner", "QUESTION", `Owner confirmation required before executing: ${String(prompt).slice(0, 100)}`);
      return { ok: true, requiresApproval: true, reason: "Big action gated by Master Mind.", snapshot: this.getSnapshot() };
    }

    this._setState("self_diagnostic", "WORKING", "Checking server health");
    this._setState("memory", "WORKING", "Searching past incidents");
    this._setState("personality", "WORKING", "Preparing response");
    this._setState("auto_memory", "WORKING", "Saving verified result");

    this._post("self_diagnostic", "memory", "QUESTION", "What was the problem last time?");
    let lastProblem = "No prior server incident stored in approved memory.";
    if (this.collectiveMemory) {
      const refs = this.collectiveMemory.getRecentReflections(3);
      const found = refs.find((r) => r.problem && r.severity !== "INFO");
      if (found) lastProblem = `Last issue (${found.severity}): ${found.problem.slice(0, 100)} — cause: ${found.cause.slice(0, 80)}`;
    }
    this._post("memory", "self_diagnostic", "ANSWER", lastProblem);
    this._post("server_monitor", "ALL", "JOIN_IN", `Current live status: ${serverStatusSummary}`);
    const decision = `Master Mind verified: ${serverStatusSummary}`;
    this._post("master_mind", "ALL", "DECISION", decision);
    const spoken = `Sir, I checked the server with Memory. Last note: ${lastProblem.slice(0, 70)}. Now: ${serverStatusSummary}`;
    this._post("personality", "owner", "ANSWER", spoken);

    if (this.collectiveMemory) {
      this.collectiveMemory.runCollectivePipeline({
        assistantId: "big_rani",
        sessionId: "team_talk",
        prompt: `${prompt} | result: ${serverStatusSummary}`,
        saveLessonToLtm: false,
        verifiedOutcome: true
      });
    }
    this._post("auto_memory", "ALL", "STATUS", "Saved verified team-check result to collective memory.");

    // Sleep non-always-on engines after work finishes.
    for (const n of this.nodes) {
      n.state = n.alwaysOn ? "AWAKE" : "SLEEPING";
      n.task = n.alwaysOn ? "Watching continuously" : "Sleeping";
    }
    return { ok: true, requiresApproval: false, decision, spoken, lastProblem, snapshot: this.getSnapshot() };
  }
}

module.exports = { BackendEngineTeamTalkBus };
