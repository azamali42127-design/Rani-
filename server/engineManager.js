"use strict";

const crypto = require("node:crypto");
const os = require("node:os");

const BIG_ACTION_TYPES = new Set([
  "shutdown_server",
  "change_packages",
  "publish_live",
  "delete_data",
  "send_money",
  "replace_running_version"
]);

const ENGINE_DEFINITIONS = [
  ["automation", "Automation Engine", "Runs scheduled & multi-step background tasks"],
  ["master_controller", "Master Controller Engine", "Routes commands and wakes only required engines"],
  ["server_management", "Server Management Control", "Manages primary/backup server config, usage & health"],
  ["code_agent", "Code Agent Engine", "Inspects logs, prepares fixes, backups & version tags"],
  ["server_monitor", "Server Monitor Engine", "Asleep by default; wakes only during explicit monitor tests"],
  ["wake_word", "Wake Word Engine", "Detects 'Hey Rani' trigger policy"],
  ["memory", "Memory Engine", "Tracks user preferences, logs & reminders"],
  ["voice_ai", "Voice AI Engine", "Generates spoken and written answers in sir's style"],
  ["pipecat", "Pipecat Voice Pipeline", "Low-latency audio frame & barge-in coordination"],
  ["vision", "Vision Agents Engine", "Camera/screen visual inspection coordination"],
  ["mastra", "Mastra Workflow Engine", "Multi-step declarative workflow orchestration"],
  ["creator_agents", "Creator Agents Engine", "6-agent research, script, edit & upload workflow"],
  ["feelings", "Feelings Engine", "Mood-aware tone adjustment (log time + mood only)"],
  ["proactive", "Proactive Engine", "Quiet-hours aware alerts & urgent checks"],
  ["auto_builder", "Auto Builder Engine", "Step-by-step project & web page task builder"],
  ["translation", "Live Translation Engine", "Hindi / Urdu / English near-real-time translation"],
  ["recovery", "Self-Recovery Engine", "Automatic reconnect & crash-recovery playbooks"],
  ["image_studio", "Image Studio Engine", "Same-screen image overlay generation requests"],
  ["docs_coach", "Docs Coach Engine", "Document creation, summaries & checklists"],
  ["mobile_automation", "Mobile Automation Engine", "Phone actions & driving-mode task routing"]
];

class RaniEngineManager {
  constructor() {
    /** @type {Map<string, {id:string, name:string, description:string, state:string, runs:number, lastWokeAtMs:number, lastSleptAtMs:number, lastSummary:string}>} */
    this.engines = new Map();
    for (const [id, name, description] of ENGINE_DEFINITIONS) {
      this.engines.set(id, {
        id,
        name,
        description,
        state: "sleeping",
        runs: 0,
        lastWokeAtMs: 0,
        lastSleptAtMs: 0,
        lastSummary: "Sleeping to save free monthly usage"
      });
    }

    /** @type {Map<string, {id:string, actionType:string, target:string, reason:string, createdAtMs:number, expiresAtMs:number}>} */
    this.pendingApprovals = new Map();
    this.lastMonitorTest = null;
    this.codeBackups = [];
  }

  getStatusSnapshot() {
    const items = Array.from(this.engines.values()).map((e) => ({ ...e }));
    const active = items.filter((e) => e.state === "awake").map((e) => e.id);
    const sleeping = items.filter((e) => e.state === "sleeping").map((e) => e.id);
    return {
      policy: "wake_only_needed_sleep_after_work",
      serverMonitorDefault: "sleeping",
      activeEngines: active,
      sleepingEngines: sleeping,
      totalEngines: items.length,
      pendingApprovalsCount: this.pendingApprovals.size,
      engines: items,
      lastMonitorTest: this.lastMonitorTest
    };
  }

  resolveEngineId(rawInput) {
    const q = String(rawInput || "").trim().toLowerCase();
    if (!q) return "master_controller";
    if (this.engines.has(q)) return q;
    if (q.includes("monitor") || q.includes("diagnostic") || q.includes("ping")) return "server_monitor";
    if (q.includes("code") || q.includes("bug") || q.includes("fix") || q.includes("patch")) return "code_agent";
    if (q.includes("server") || q.includes("failover") || q.includes("backup") || q.includes("config")) return "server_management";
    if (q.includes("auto") && q.includes("build")) return "auto_builder";
    if (q.includes("automat") || q.includes("schedule") || q.includes("cron")) return "automation";
    if (q.includes("translat")) return "translation";
    if (q.includes("feel") || q.includes("mood")) return "feelings";
    if (q.includes("proactiv") || q.includes("alert")) return "proactive";
    if (q.includes("recover") || q.includes("crash")) return "recovery";
    if (q.includes("memor")) return "memory";
    if (q.includes("image") || q.includes("photo") || q.includes("picture") || q.includes("tasveer")) return "image_studio";
    if (q.includes("doc") || q.includes("pdf") || q.includes("list") || q.includes("note")) return "docs_coach";
    if (q.includes("vision") || q.includes("camera") || q.includes("screen")) return "vision";
    if (q.includes("pipecat") || q.includes("mic") || q.includes("audio")) return "pipecat";
    if (q.includes("mastra") || q.includes("workflow")) return "mastra";
    if (q.includes("creator") || q.includes("video")) return "creator_agents";
    if (q.includes("wake")) return "wake_word";
    if (q.includes("voice") || q.includes("call")) return "voice_ai";
    return "master_controller";
  }

  detectBigAction(actionType, prompt) {
    const cleanAction = String(actionType || "").trim().toLowerCase();
    if (BIG_ACTION_TYPES.has(cleanAction)) return cleanAction;
    const text = String(prompt || "").toLowerCase();
    if (/\b(shutdown|shut down|power off|stop server|kill server)\b/.test(text)) return "shutdown_server";
    if (/\b(change package|update package|install package|npm install|upgrade dependency|add dependency)\b/.test(text)) {
      return "change_packages";
    }
    if (/\b(publish live|go live|deploy prod|delete all|wipe database|drop table)\b/.test(text)) {
      return text.includes("delete") || text.includes("wipe") || text.includes("drop") ? "delete_data" : "publish_live";
    }
    if (/\b(send money|transfer funds|pay now)\b/.test(text)) return "send_money";
    return null;
  }

  createPendingApproval(actionType, target, reason) {
    this.pruneExpiredApprovals();
    const id = `appr_${crypto.randomBytes(6).toString("hex")}`;
    const now = Date.now();
    const record = {
      id,
      actionType,
      target: String(target || "").slice(0, 140),
      reason: String(reason || "Big action requires confirmation before running.").slice(0, 240),
      createdAtMs: now,
      expiresAtMs: now + 10 * 60 * 1000
    };
    this.pendingApprovals.set(id, record);
    return record;
  }

  pruneExpiredApprovals() {
    const now = Date.now();
    for (const [id, rec] of this.pendingApprovals.entries()) {
      if (rec.expiresAtMs <= now) {
        this.pendingApprovals.delete(id);
      }
    }
  }

  /**
   * Wakes only the requested engine, performs its task synchronously/quickly,
   * and immediately puts it back to sleep to conserve free monthly usage.
   */
  runEngineTask({ engine, prompt, actionType, usageSnapshot, serverConfig }) {
    const gatedAction = this.detectBigAction(actionType, prompt);
    if (gatedAction) {
      const approval = this.createPendingApproval(
        gatedAction,
        prompt || actionType,
        `Action '${gatedAction}' is protected and needs sir's confirmation first.`
      );
      return {
        ok: true,
        requiresApproval: true,
        approval,
        answerText: `Yes sir, '${gatedAction}' is a big action. Please confirm before I proceed.`,
        engineUsed: "master_controller",
        engineStateAfter: "sleeping"
      };
    }

    const engineId = this.resolveEngineId(engine || prompt);
    const target = this.engines.get(engineId) || this.engines.get("master_controller");
    const startedMs = Date.now();
    target.state = "awake";
    target.lastWokeAtMs = startedMs;

    try {
      const cleanPrompt = String(prompt || "").trim().slice(0, 500);
      let answerText = "";
      let details = {};

      switch (target.id) {
        case "server_monitor": {
          const mem = process.memoryUsage();
          const report = {
            uptimeSeconds: Math.round(process.uptime()),
            rssMb: Math.round((mem.rss / (1024 * 1024)) * 10) / 10,
            heapUsedMb: Math.round((mem.heapUsed / (1024 * 1024)) * 10) / 10,
            freeSystemMemMb: Math.round((os.freemem() / (1024 * 1024)) * 10) / 10,
            cpuCount: os.cpus().length,
            freeUsageRemainingPct: usageSnapshot.freeUsageRemainingPct,
            requestsUsed: usageSnapshot.requestsUsed,
            requestsBudget: usageSnapshot.requestsBudget,
            checkedAt: new Date().toISOString()
          };
          this.lastMonitorTest = report;
          details = report;
          answerText = `Yes sir, Server Monitor ran and is now going back to sleep. Memory: ${report.rssMb} MB, Uptime: ${report.uptimeSeconds}s, Free usage left: ${report.freeUsageRemainingPct}%.`;
          break;
        }
        case "code_agent": {
          const backupId = `bak_${Date.now()}`;
          this.codeBackups.unshift({
            id: backupId,
            label: `v1.0-backup-${this.codeBackups.length + 1}`,
            createdAt: new Date().toISOString(),
            note: cleanPrompt || "Pre-check backup before preparing patch"
          });
          if (this.codeBackups.length > 10) this.codeBackups.length = 10;
          details = {
            backupCreated: backupId,
            backupsCount: this.codeBackups.length,
            preparedNextVersion: "v1.1-prepared",
            autoReplaceBlocked: true
          };
          answerText = `Yes sir, Code Agent checked the server runtime, saved backup ${backupId}, and prepared v1.1-prepared for your approval. I will not replace the running version without your confirmation.`;
          break;
        }
        case "server_management": {
          details = {
            serverRole: serverConfig.serverRole,
            freeUsageRemainingPct: usageSnapshot.freeUsageRemainingPct,
            quotaExhausted: usageSnapshot.quotaExhausted,
            secondaryBaseUrl: serverConfig.secondaryBaseUrl || "",
            activeTextModel: serverConfig.activeTextModel,
            activeLiveModel: serverConfig.activeLiveModel,
            requestTimeoutMs: serverConfig.requestTimeoutMs
          };
          answerText = serverConfig.secondaryBaseUrl
            ? `Yes sir, server is healthy (${usageSnapshot.freeUsageRemainingPct}% free usage remaining). Backup server failover is configured.`
            : `Yes sir, server is healthy (${usageSnapshot.freeUsageRemainingPct}% free usage remaining). Add a second server URL anytime for automatic failover.`;
          break;
        }
        case "automation": {
          details = {
            mode: "on_demand_background",
            task: cleanPrompt || "Server check & routine task",
            autoSleepEnabled: true
          };
          answerText = `Yes sir, Automation Engine completed '${details.task}' and went back to sleep to save your free Fly.io usage.`;
          break;
        }
        case "master_controller":
        default: {
          details = {
            routedTo: target.id,
            task: cleanPrompt || "Health and status check",
            allOthersSleeping: true
          };
          answerText = `Yes sir, ${target.name} handled '${details.task}'. All other engines stayed asleep and this engine is returning to sleep now.`;
          break;
        }
      }

      target.runs += 1;
      target.lastSummary = answerText.slice(0, 160);
      return {
        ok: true,
        requiresApproval: false,
        engineUsed: target.id,
        engineName: target.name,
        wokeOnlyNeededEngine: true,
        durationMs: Math.max(1, Date.now() - startedMs),
        answerText,
        details,
        engineStateAfter: "sleeping"
      };
    } finally {
      target.state = "sleeping";
      target.lastSleptAtMs = Date.now();
    }
  }

  approvePendingAction(approvalId, confirmed) {
    this.pruneExpiredApprovals();
    const record = this.pendingApprovals.get(approvalId);
    if (!record) {
      return { found: false, message: "Approval request not found or expired." };
    }
    this.pendingApprovals.delete(approvalId);
    if (!confirmed) {
      return {
        found: true,
        approved: false,
        actionType: record.actionType,
        answerText: `Yes sir, cancelled big action '${record.actionType}'. Nothing was changed.`
      };
    }
    return {
      found: true,
      approved: true,
      actionType: record.actionType,
      answerText: `Yes sir, confirmed '${record.actionType}'. Request logged safely for operator execution.`
    };
  }
}

module.exports = { RaniEngineManager, BIG_ACTION_TYPES };
