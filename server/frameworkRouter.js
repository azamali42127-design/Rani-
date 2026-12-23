"use strict";

const { runWithAdk, ADK_MODEL } = require("./adkEngine");
const { runWithCrewAI } = require("./crewaiEngine");
const { runWithLangGraph, listCheckpoints } = require("./langgraphEngine");
const { DESIGN_AGENT_DEFS } = require("./designAgents");

const FRAMEWORKS = Object.freeze(["google_adk", "langgraph", "crewai"]);

/**
 * Smart Tri-Framework Router across Google ADK, LangGraph, and CrewAI.
 * - Automatically picks the best framework for every task (never asks the user).
 * - Tracks live latency/success/failure stats to steer around stalled frameworks.
 * - Automatically fails over to the next healthy framework and logs exact error/switchover notes.
 */
class RaniFrameworkRouter {
  constructor() {
    this.stats = new Map();
    for (const fw of FRAMEWORKS) {
      this.stats.set(fw, {
        framework: fw,
        runs: 0,
        successes: 0,
        failures: 0,
        consecutiveFailures: 0,
        avgLatencyMs: 250,
        lastError: "",
        lastUpdatedAt: ""
      });
    }
    this.lastRun = null;
  }

  score(fw) {
    const s = this.stats.get(fw);
    if (!s) return 0;
    const rate = s.runs === 0 ? 0.92 : s.successes / s.runs;
    const lat = Math.max(0, Math.min(30, 30 - s.avgLatencyMs / 250));
    const penalty = Math.min(84, s.consecutiveFailures * 30);
    return Math.max(0, Math.round((rate * 70 + lat - penalty) * 100) / 100);
  }

  record(fw, { ok, latencyMs, error = "" }) {
    const cur = this.stats.get(fw) || {
      framework: fw,
      runs: 0,
      successes: 0,
      failures: 0,
      consecutiveFailures: 0,
      avgLatencyMs: 250,
      lastError: "",
      lastUpdatedAt: ""
    };
    const lat = Math.max(1, Number(latencyMs) || 1);
    const updated = {
      framework: fw,
      runs: cur.runs + 1,
      successes: cur.successes + (ok ? 1 : 0),
      failures: cur.failures + (ok ? 0 : 1),
      consecutiveFailures: ok ? 0 : cur.consecutiveFailures + 1,
      avgLatencyMs: Math.round((cur.runs === 0 ? lat : cur.avgLatencyMs * 0.65 + lat * 0.35) * 10) / 10,
      lastError: ok ? "" : String(error || "framework_error").slice(0, 140),
      lastUpdatedAt: new Date().toISOString()
    };
    this.stats.set(fw, updated);
    return updated;
  }

  getStatusSnapshot() {
    return {
      coreModel: ADK_MODEL,
      frameworks: FRAMEWORKS.map((fw) => ({
        ...this.stats.get(fw),
        performanceScore: this.score(fw)
      })).sort((a, b) => b.performanceScore - a.performanceScore),
      designAgents: DESIGN_AGENT_DEFS.map((d) => ({
        id: d.id,
        name: d.name,
        urduLabel: d.urduLabel,
        role: d.role,
        state: "sleeping"
      })),
      checkpointsCount: listCheckpoints().length,
      lastRun: this.lastRun
    };
  }

  pickFrameworkOrder(prompt, preferred = null, threadId = null) {
    if (preferred && FRAMEWORKS.includes(preferred)) {
      return [preferred, ...FRAMEWORKS.filter((f) => f !== preferred)];
    }
    const q = String(prompt || "").toLowerCase();
    let best = "google_adk";

    if (threadId || /\b(resume|checkpoint|continue|state|workflow|step|retry|recover)\b/i.test(q) || q.includes("وہیں سے") || q.includes("حالت") || q.includes("دوبارہ شروع")) {
      best = "langgraph";
    } else if (/\b(crew|role|strategy|campaign|team plan|marketing|reseller plan|deal plan)\b/i.test(q) || q.includes("کردار") || q.includes("منصوبہ")) {
      best = "crewai";
    } else {
      best = "google_adk";
    }

    return [...FRAMEWORKS].sort((a, b) => {
      const sa = this.stats.get(a);
      const sb = this.stats.get(b);
      const boostA = a === best && (sa?.consecutiveFailures || 0) === 0 ? 12 : 0;
      const boostB = b === best && (sb?.consecutiveFailures || 0) === 0 ? 12 : 0;
      return (this.score(b) + boostB) - (this.score(a) + boostA);
    });
  }

  async executeFramework(fw, params) {
    switch (fw) {
      case "langgraph":
        return runWithLangGraph(params);
      case "crewai":
        return runWithCrewAI(params);
      case "google_adk":
      default:
        return runWithAdk(params);
    }
  }

  async runAuto({
    prompt,
    agentIds = null,
    preferredFramework = null,
    threadId = null,
    designMode = true,
    simulateFailureFor = null,
    simulateInterruptAtStep = null
  }) {
    const startedAt = Date.now();
    const order = this.pickFrameworkOrder(prompt, preferredFramework, threadId);
    const firstPick = order[0];
    const attempted = [];
    const errors = [];
    let switchoverNote = "";
    let winner = null;

    for (let i = 0; i < order.length; i += 1) {
      const fw = order[i];
      attempted.push(fw);
      const tStart = Date.now();
      try {
        if (simulateFailureFor && simulateFailureFor === fw) {
          throw new Error(`Simulated ${fw} failure`);
        }
        const res = await this.executeFramework(fw, {
          prompt,
          agentIds,
          threadId,
          designMode,
          simulateInterruptAtStep: fw === "langgraph" ? simulateInterruptAtStep : null
        });
        const latencyMs = Math.max(1, Date.now() - tStart);
        this.record(fw, { ok: true, latencyMs });
        winner = res;
        if (i > 0) {
          switchoverNote = `${firstPick} fail hua → automatically ${fw} par switch kiya.`;
        }
        break;
      } catch (err) {
        const latencyMs = Math.max(1, Date.now() - tStart);
        const reason = String(err?.message || "framework_error").slice(0, 140);
        this.record(fw, { ok: false, latencyMs, error: reason });
        errors.push(`${fw}: ${reason}`);
      }
    }

    if (!winner) {
      return {
        ok: false,
        coreModel: ADK_MODEL,
        selectedFramework: firstPick,
        frameworkUsed: attempted[attempted.length - 1] || firstPick,
        attemptedFrameworks: attempted,
        errors,
        switchoverNote: `Tamam frameworks fail hue: ${attempted.join(" → ")}`,
        designs: [],
        combinedText: `Error: ${errors.join(" | ")}`,
        spokenSummary: `Sir, design task fail hua. Wajah: ${errors[0] || "unknown error"}.`,
        durationMs: Math.max(1, Date.now() - startedAt)
      };
    }

    const count = Array.isArray(winner.designs) ? winner.designs.length : 0;
    const spokenSummary = switchoverNote
      ? `Sir, ${count} design tayyar ho gaye (${winner.framework} par auto-switch karke). Screen par dikha diye hain.`
      : `Sir, ${winner.framework} team ne ${count} design tayyar kar diye hain. Screen par copy button ke saath dikha diye hain.`;

    const out = {
      ...winner,
      selectedFramework: firstPick,
      frameworkUsed: winner.framework,
      attemptedFrameworks: attempted,
      usedFailover: attempted.length > 1,
      errors,
      switchoverNote,
      spokenSummary,
      totalDurationMs: Math.max(1, Date.now() - startedAt)
    };
    this.lastRun = {
      completedAt: new Date().toISOString(),
      frameworkUsed: out.frameworkUsed,
      designCount: count,
      usedFailover: out.usedFailover,
      agentsWoken: out.agentsWoken || []
    };
    return out;
  }
}

module.exports = { RaniFrameworkRouter, FRAMEWORKS };
