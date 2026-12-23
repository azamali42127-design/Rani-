"use strict";

const crypto = require("node:crypto");

const CORE_TASK_MODEL = "models/gemini-3.5-flash-lite";

const BACKUP_MATRIX = Object.freeze({
  google_search: ["server_management", "master_controller"],
  image_studio: ["creator_agents", "master_controller"],
  code_agent: ["automation", "master_controller"],
  docs_coach: ["memory", "master_controller"],
  translation: ["voice_ai", "master_controller"],
  vision: ["master_controller"],
  pipecat: ["voice_ai", "master_controller"],
  mastra: ["automation", "master_controller"],
  creator_agents: ["automation", "master_controller"],
  automation: ["mastra", "master_controller"],
  server_management: ["recovery", "master_controller"],
  server_monitor: ["server_management", "master_controller"],
  recovery: ["server_management", "master_controller"],
  memory: ["docs_coach", "master_controller"],
  feelings: ["voice_ai", "master_controller"],
  proactive: ["automation", "master_controller"],
  auto_builder: ["code_agent", "master_controller"],
  mobile_automation: ["automation", "master_controller"],
  wake_word: ["voice_ai", "master_controller"],
  voice_ai: ["master_controller"],
  master_controller: ["automation", "server_management"]
});

const DOMAIN_KEYWORDS = Object.freeze([
  ["code_agent", ["code", "bug", "error", "fix", "patch", "deploy", "api", "node", "kotlin", "کوڈ", "بگ", "ایرر", "ڈپلائے"]],
  ["server_management", ["server", "railway", "fly.io", "failover", "backup", "config", "سرور"]],
  ["server_monitor", ["monitor", "diagnostic", "health", "ping", "uptime", "memory", "مانیٹر"]],
  ["image_studio", ["image", "photo", "poster", "thumbnail", "logo", "tasveer", "draw", "تصویر", "فوٹو", "پوسٹر", "لوگو"]],
  ["docs_coach", ["doc", "pdf", "summary", "report", "checklist", "note", "خلاصہ", "رپورٹ", "دستاویز"]],
  ["translation", ["translate", "tarjuma", "urdu mein", "english mein", "ترجمہ"]],
  ["creator_agents", ["creator", "video", "youtube", "reel", "short", "ویڈیو"]],
  ["automation", ["automate", "schedule", "cron", "routine", "آٹومیشن"]],
  ["auto_builder", ["auto build", "build app", "web page", "website", "ویب"]],
  ["vision", ["vision", "camera", "screen", "کیمرا", "اسکرین"]],
  ["pipecat", ["pipecat", "mic", "audio", "مائیک"]],
  ["mastra", ["mastra", "workflow", "ورک فلو"]],
  ["memory", ["memory", "remember", "recall", "یاد"]],
  ["feelings", ["feel", "mood", "احساس"]],
  ["proactive", ["proactive", "alert", "الرٹ"]],
  ["recovery", ["recover", "crash", "reconnect", "ریکوری"]],
  ["mobile_automation", ["mobile", "driving", "bike", "فون"]],
  ["wake_word", ["wake", "hey rani"]],
  ["voice_ai", ["voice", "speak", "call", "آواز"]]
]);

function computeScore(stats) {
  const runs = stats.runs || 0;
  const successes = stats.successes || 0;
  const consecutiveFailures = stats.consecutiveFailures || 0;
  const avgLatencyMs = Number.isFinite(stats.avgLatencyMs) ? stats.avgLatencyMs : 350;
  const successRate = runs === 0 ? 0.9 : successes / runs;
  const latencyScore = Math.max(0, Math.min(30, 30 - avgLatencyMs / 250));
  const failurePenalty = Math.min(84, consecutiveFailures * 28);
  return Math.max(0, Math.round((successRate * 70 + latencyScore - failurePenalty) * 100) / 100);
}

function runWithTimeout(promiseFactory, timeoutMs, label) {
  const safeTimeout = Math.max(50, Number(timeoutMs) || 4000);
  let timer = null;
  const timeoutPromise = new Promise((_, reject) => {
    timer = setTimeout(() => {
      const err = new Error(`${label} timeout (${safeTimeout}ms)`);
      err.code = "ENGINE_TIMEOUT";
      reject(err);
    }, safeTimeout);
    if (typeof timer.unref === "function") timer.unref();
  });
  return Promise.race([
    Promise.resolve().then(() => promiseFactory()),
    timeoutPromise
  ]).finally(() => {
    if (timer) clearTimeout(timer);
  });
}

class RaniTeamOrchestrator {
  constructor({ engineManager, coreModel = CORE_TASK_MODEL } = {}) {
    this.engineManager = engineManager;
    this.coreModel = coreModel;
    /** @type {Map<string, {engineId:string, runs:number, successes:number, failures:number, timeouts:number, consecutiveFailures:number, avgLatencyMs:number, lastError:string, lastUpdatedAt:string}>} */
    this.stats = new Map();
    this.lastRun = null;
  }

  getStatsFor(engineId) {
    const existing = this.stats.get(engineId);
    if (existing) {
      return { ...existing, performanceScore: computeScore(existing) };
    }
    const base = {
      engineId,
      runs: 0,
      successes: 0,
      failures: 0,
      timeouts: 0,
      consecutiveFailures: 0,
      avgLatencyMs: 350,
      lastError: "",
      lastUpdatedAt: ""
    };
    return { ...base, performanceScore: computeScore(base) };
  }

  getAllStats() {
    return Array.from(this.stats.values())
      .map((s) => ({ ...s, performanceScore: computeScore(s) }))
      .sort((a, b) => b.performanceScore - a.performanceScore);
  }

  recordOutcome(engineId, { succeeded, latencyMs, timedOut = false, errorMessage = "" }) {
    const prev = this.stats.get(engineId) || {
      engineId,
      runs: 0,
      successes: 0,
      failures: 0,
      timeouts: 0,
      consecutiveFailures: 0,
      avgLatencyMs: 350,
      lastError: "",
      lastUpdatedAt: ""
    };
    const safeLat = Math.max(1, Number(latencyMs) || 1);
    const nextAvg = prev.runs === 0 ? safeLat : prev.avgLatencyMs * 0.65 + safeLat * 0.35;
    const updated = {
      engineId,
      runs: prev.runs + 1,
      successes: prev.successes + (succeeded ? 1 : 0),
      failures: prev.failures + (succeeded ? 0 : 1),
      timeouts: prev.timeouts + (timedOut ? 1 : 0),
      consecutiveFailures: succeeded ? 0 : prev.consecutiveFailures + 1,
      avgLatencyMs: Math.round(nextAvg * 10) / 10,
      lastError: succeeded ? "" : String(errorMessage || "engine_error").slice(0, 140),
      lastUpdatedAt: new Date().toISOString()
    };
    this.stats.set(engineId, updated);
    return updated;
  }

  selectBestEngineOrder(preferredEngine, extraBackups = []) {
    const raw = [
      preferredEngine,
      ...extraBackups,
      ...(BACKUP_MATRIX[preferredEngine] || []),
      "master_controller"
    ];
    const unique = Array.from(new Set(raw.filter(Boolean)));
    return unique.sort((a, b) => {
      const sa = this.getStatsFor(a);
      const sb = this.getStatsFor(b);
      const boostA = a === preferredEngine && sa.consecutiveFailures === 0 ? 6 : 0;
      const boostB = b === preferredEngine && sb.consecutiveFailures === 0 ? 6 : 0;
      const diff = (sb.performanceScore + boostB) - (sa.performanceScore + boostA);
      if (diff !== 0) return diff;
      if (a === preferredEngine) return -1;
      if (b === preferredEngine) return 1;
      return 0;
    });
  }

  matchEngineForSubTask(text, hint = "") {
    const q = String(text || "").toLowerCase();
    for (const [engineId, words] of DOMAIN_KEYWORDS) {
      if (words.some((w) => q.includes(w))) return engineId;
    }
    if (hint && this.engineManager?.engines?.has(hint)) return hint;
    return this.engineManager ? this.engineManager.resolveEngineId(text) : "master_controller";
  }

  planSubTasks(prompt, primaryHint = "") {
    const clean = String(prompt || "").trim();
    if (!clean) return [];

    const rawSegments = clean
      .split(/(?:\n+|;|(?:\s+(?:aur|and|phir|then|also|plus)\s+)|(?:،|۔|\s+اور\s+|\s+پھر\s+|\s+بھی\s+))/i)
      .map((s) => s.trim())
      .filter((s) => s.length >= 4);

    let chosenSegments = rawSegments.length >= 2 && rawSegments.length <= 4 ? rawSegments : null;

    if (!chosenSegments) {
      const q = clean.toLowerCase();
      const matchedDomains = [];
      for (const [engineId, words] of DOMAIN_KEYWORDS) {
        if (words.some((w) => q.includes(w))) matchedDomains.push(engineId);
      }
      if (matchedDomains.length >= 2) {
        chosenSegments = matchedDomains.slice(0, 3).map((eng) => ({ text: clean, forcedEngine: eng }));
      } else {
        chosenSegments = [clean];
      }
    }

    return chosenSegments.slice(0, 4).map((seg, idx) => {
      const subPrompt = typeof seg === "string" ? seg : seg.text;
      const preferredEngine = typeof seg === "string"
        ? this.matchEngineForSubTask(subPrompt, idx === 0 ? primaryHint : "")
        : seg.forcedEngine;
      const backups = BACKUP_MATRIX[preferredEngine] || ["master_controller"];
      return {
        id: `sub_${idx + 1}_${crypto.randomBytes(2).toString("hex")}`,
        title: `Team #${idx + 1} (${preferredEngine}): ${subPrompt.slice(0, 45)}`,
        subPrompt: subPrompt.slice(0, 500),
        preferredEngine,
        backupEngines: [...backups]
      };
    });
  }

  async runTeamTask({
    prompt,
    primaryHint = "",
    subTasks = null,
    timeoutMs = 4000,
    usageSnapshot = { freeUsageRemainingPct: 100, requestsUsed: 0, requestsBudget: 100000, quotaExhausted: false },
    serverConfig = { serverRole: "primary", activeTextModel: this.coreModel },
    customExecutor = null
  }) {
    const cleanPrompt = String(prompt || "").trim();
    const runId = `team_${crypto.randomBytes(4).toString("hex")}`;
    const startedAt = Date.now();

    // Security / Big-action gate before spawning any parallel workers.
    if (this.engineManager) {
      const gated = this.engineManager.detectBigAction("", cleanPrompt);
      if (gated) {
        const approval = this.engineManager.createPendingApproval(
          gated,
          cleanPrompt,
          `Action '${gated}' is protected and needs sir's confirmation first.`
        );
        return {
          ok: true,
          runId,
          coreModel: serverConfig?.activeTextModel || this.coreModel,
          requiresApproval: true,
          approval,
          subTasksTotal: 0,
          subTasksDone: 0,
          subTasksFailed: 0,
          failoverCount: 0,
          results: [],
          errors: [],
          switchovers: [],
          combinedSummary: `Yes sir, '${gated}' is a big action. Please confirm before I proceed.`,
          spokenSummary: `Sir, '${gated}' bara action hai. Pehle aapki ijazat chahiye.`,
          totalDurationMs: Math.max(1, Date.now() - startedAt)
        };
      }
    }

    const planned = Array.isArray(subTasks) && subTasks.length > 0
      ? subTasks.slice(0, 4).map((t, idx) => ({
          id: t.id || `sub_${idx + 1}_${crypto.randomBytes(2).toString("hex")}`,
          title: t.title || `Team #${idx + 1}`,
          subPrompt: String(t.subPrompt || t.prompt || cleanPrompt).slice(0, 500),
          preferredEngine: String(t.preferredEngine || t.engine || primaryHint || "master_controller"),
          backupEngines: Array.isArray(t.backupEngines) ? t.backupEngines.map(String) : (BACKUP_MATRIX[t.preferredEngine] || ["master_controller"])
        }))
      : this.planSubTasks(cleanPrompt, primaryHint);

    if (planned.length === 0) {
      return {
        ok: false,
        runId,
        coreModel: serverConfig?.activeTextModel || this.coreModel,
        requiresApproval: false,
        subTasksTotal: 0,
        subTasksDone: 0,
        subTasksFailed: 0,
        failoverCount: 0,
        results: [],
        errors: ["Prompt is required for team execution."],
        switchovers: [],
        combinedSummary: "Error: Prompt khali hai.",
        spokenSummary: "Sir, koi task text nahi mila.",
        totalDurationMs: 1
      };
    }

    const execFn = customExecutor || (async (engineId, spec) => {
      return this.engineManager.runEngineTask({
        engine: engineId,
        prompt: spec.subPrompt,
        actionType: "",
        usageSnapshot,
        serverConfig
      });
    });

    // Execute every sub-task in parallel using Promise.all
    const results = await Promise.all(
      planned.map(async (spec) => {
        const candidateOrder = this.selectBestEngineOrder(spec.preferredEngine, spec.backupEngines);
        const firstChoice = candidateOrder[0];
        const attempted = [];
        const attemptErrors = [];
        let switchoverNote = "";
        let winner = null;
        let usedFailover = false;
        const subStarted = Date.now();

        for (let i = 0; i < candidateOrder.length; i += 1) {
          const candidate = candidateOrder[i];
          attempted.push(candidate);
          const attemptStarted = Date.now();
          try {
            const out = await runWithTimeout(
              () => execFn(candidate, spec),
              timeoutMs,
              candidate
            );
            const latencyMs = Math.max(1, Date.now() - attemptStarted);
            if (!out || out.ok === false) {
              const reason = out?.error || "engine_returned_failure";
              throw new Error(reason);
            }
            this.recordOutcome(candidate, { succeeded: true, latencyMs });
            winner = {
              engineUsed: out.engineUsed || candidate,
              answerText: String(out.answerText || "").trim()
            };
            if (i > 0) {
              usedFailover = true;
              switchoverNote = `${firstChoice} fail/stall hua → automatically ${candidate} par switch kiya.`;
            }
            break;
          } catch (err) {
            const latencyMs = Math.max(1, Date.now() - attemptStarted);
            const timedOut = err?.code === "ENGINE_TIMEOUT";
            const reason = String(err?.message || "unknown_error").slice(0, 120);
            this.recordOutcome(candidate, {
              succeeded: false,
              latencyMs,
              timedOut,
              errorMessage: reason
            });
            attemptErrors.push(`${candidate}: ${reason}`);
          }
        }

        const durationMs = Math.max(1, Date.now() - subStarted);
        if (winner) {
          return {
            id: spec.id,
            title: spec.title,
            subPrompt: spec.subPrompt,
            selectedEngine: firstChoice,
            engineUsed: winner.engineUsed,
            attemptedEngines: attempted,
            status: usedFailover ? "switched_fallback" : "done",
            outputText: winner.answerText,
            errorNote: attemptErrors.join(" | "),
            switchoverNote,
            usedFailover,
            durationMs
          };
        }
        return {
          id: spec.id,
          title: spec.title,
          subPrompt: spec.subPrompt,
          selectedEngine: firstChoice,
          engineUsed: attempted[attempted.length - 1] || firstChoice,
          attemptedEngines: attempted,
          status: "failed",
          outputText: "",
          errorNote: attemptErrors.join(" | ") || "All backup engines failed.",
          switchoverNote: attempted.length > 1 ? `Tried backups: ${attempted.join(" → ")}` : "",
          usedFailover: attempted.length > 1,
          durationMs
        };
      })
    );

    const subTasksDone = results.filter((r) => r.status === "done" || r.status === "switched_fallback").length;
    const subTasksFailed = results.filter((r) => r.status === "failed").length;
    const failoverCount = results.filter((r) => r.usedFailover).length;
    const errors = results.map((r) => r.errorNote).filter(Boolean);
    const switchovers = results.map((r) => r.switchoverNote).filter(Boolean);
    const totalDurationMs = Math.max(1, Date.now() - startedAt);
    const activeModel = serverConfig?.activeTextModel || this.coreModel;

    const lines = [`Team Report (${results.length} parallel parts • ${activeModel} • ${totalDurationMs}ms):`];
    results.forEach((r, idx) => {
      const icon = r.status === "done" ? "✓" : r.status === "switched_fallback" ? "⇄" : "✕";
      lines.push("");
      lines.push(`${icon} Part ${idx + 1} [${r.engineUsed}]: ${r.subPrompt}`);
      if (r.outputText) lines.push(r.outputText);
      if (r.switchoverNote) lines.push(`Auto-Switch: ${r.switchoverNote}`);
      if (r.status === "failed" && r.errorNote) lines.push(`Error: ${r.errorNote}`);
    });
    const combinedSummary = lines.join("\n").trim();

    let spokenSummary = "";
    if (subTasksDone > 0 && subTasksFailed === 0) {
      spokenSummary = results.length === 1
        ? `Sir, kaam mukammal ho gaya${failoverCount > 0 ? " backup engine par auto-switch karke" : ""}.`
        : `Sir, team ke tamam ${subTasksDone} hissay aik saath mukammal ho gaye${failoverCount > 0 ? ` aur ${failoverCount} dafa auto-switch hua` : ""}.`;
    } else if (subTasksDone > 0) {
      spokenSummary = `Sir, ${subTasksDone} hissay mukammal hue aur ${subTasksFailed} mein error aaya: ${errors[0] || "unknown error"}.`;
    } else {
      spokenSummary = `Sir, team task fail hua. Wajah: ${errors[0] || "tamam engines failed"}.`;
    }

    const summary = {
      ok: subTasksDone > 0,
      runId,
      coreModel: activeModel,
      requiresApproval: false,
      subTasksTotal: results.length,
      subTasksDone,
      subTasksFailed,
      failoverCount,
      results,
      errors,
      switchovers,
      combinedSummary,
      spokenSummary,
      totalDurationMs
    };
    this.lastRun = {
      runId,
      completedAt: new Date().toISOString(),
      subTasksTotal: summary.subTasksTotal,
      subTasksDone,
      subTasksFailed,
      failoverCount,
      coreModel: activeModel
    };
    return summary;
  }
}

module.exports = { RaniTeamOrchestrator, CORE_TASK_MODEL, BACKUP_MATRIX };
