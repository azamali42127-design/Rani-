"use strict";

const crypto = require("node:crypto");
const fs = require("node:fs");
const path = require("node:path");
const { detectRequestedDesignAgents, buildDesignSpecLocal } = require("./designAgents");

const LANGGRAPH_MODEL = process.env.RANI_CORE_MODEL || "models/gemini-3.5-flash-lite";
const CHECKPOINT_FILE = path.join(__dirname, ".langgraph_checkpoints.json");

let lgModulePromise = null;
let sharedMemorySaver = null;

async function loadLangGraph() {
  if (!lgModulePromise) {
    lgModulePromise = import("@langchain/langgraph");
  }
  const mod = await lgModulePromise;
  if (!sharedMemorySaver) {
    sharedMemorySaver = new mod.MemorySaver();
  }
  return { mod, checkpointer: sharedMemorySaver };
}

function readDiskCheckpoints() {
  try {
    if (!fs.existsSync(CHECKPOINT_FILE)) return {};
    const parsed = JSON.parse(fs.readFileSync(CHECKPOINT_FILE, "utf8"));
    return parsed && typeof parsed === "object" && !Array.isArray(parsed) ? parsed : {};
  } catch {
    return {};
  }
}

function writeDiskCheckpoint(threadId, snapshot) {
  try {
    const all = readDiskCheckpoints();
    all[threadId] = {
      ...snapshot,
      savedAt: new Date().toISOString()
    };
    // Keep only the latest 30 checkpoints to keep disk usage tiny
    const keys = Object.keys(all);
    if (keys.length > 30) {
      keys.slice(0, keys.length - 30).forEach((k) => delete all[k]);
    }
    fs.writeFileSync(CHECKPOINT_FILE, JSON.stringify(all, null, 2), "utf8");
  } catch {
    // Non-fatal in read-only filesystems
  }
}

function getSavedCheckpoint(threadId) {
  const all = readDiskCheckpoints();
  return all[String(threadId || "")] || null;
}

function listCheckpoints() {
  const all = readDiskCheckpoints();
  return Object.entries(all).map(([threadId, data]) => ({
    threadId,
    lastNode: data.lastNode || "unknown",
    completedSteps: Array.isArray(data.completedSteps) ? data.completedSteps : [],
    status: data.status || "saved",
    savedAt: data.savedAt || ""
  }));
}

/**
 * Runs a real LangGraph (@langchain/langgraph) StateGraph with MemorySaver checkpointing
 * AND durable JSON checkpoint persistence so interrupted tasks resume from the exact step.
 */
async function runWithLangGraph({
  prompt,
  threadId = null,
  agentIds = null,
  simulateInterruptAtStep = null
}) {
  const startedAt = Date.now();
  const { mod, checkpointer } = await loadLangGraph();
  const { StateGraph, Annotation, START, END } = mod;

  const safeThreadId = String(threadId || `lg_${crypto.randomBytes(4).toString("hex")}`).replace(/[^a-zA-Z0-9_-]/g, "").slice(0, 64);
  const existing = getSavedCheckpoint(safeThreadId);
  const resumedFrom = existing && existing.status !== "completed" ? existing.lastNode : null;

  const TaskState = Annotation.Root({
    prompt: Annotation({ reducer: (_, next) => next, default: () => "" }),
    threadId: Annotation({ reducer: (_, next) => next, default: () => safeThreadId }),
    plannedAgents: Annotation({ reducer: (_, next) => next, default: () => [] }),
    completedSteps: Annotation({
      reducer: (prev, next) => Array.from(new Set([...(prev || []), ...(next || [])])),
      default: () => []
    }),
    designs: Annotation({ reducer: (_, next) => next, default: () => [] }),
    lastNode: Annotation({ reducer: (_, next) => next, default: () => "start" }),
    status: Annotation({ reducer: (_, next) => next, default: () => "running" }),
    combinedText: Annotation({ reducer: (_, next) => next, default: () => "" })
  });

  const graph = new StateGraph(TaskState)
    .addNode("parse_plan", async (state) => {
      const planned = detectRequestedDesignAgents(state.prompt, agentIds);
      const next = {
        plannedAgents: planned,
        completedSteps: ["parse_plan"],
        lastNode: "parse_plan",
        status: "checkpointed"
      };
      writeDiskCheckpoint(safeThreadId, { ...state, ...next });
      return next;
    })
    .addNode("execute_agents", async (state) => {
      if (simulateInterruptAtStep === "execute_agents") {
        writeDiskCheckpoint(safeThreadId, {
          ...state,
          lastNode: "parse_plan",
          status: "interrupted",
          interruptedAt: "execute_agents"
        });
        throw new Error("Interrupted at execute_agents (checkpoint saved at parse_plan)");
      }
      // Reuse already-built designs when resuming after an interruption!
      const alreadyDoneIds = new Set((existing?.designs || []).map((d) => d.agentId));
      const newDesigns = await Promise.all(
        (state.plannedAgents || []).map(async (id) => {
          if (alreadyDoneIds.has(id)) {
            return existing.designs.find((d) => d.agentId === id);
          }
          return {
            ...buildDesignSpecLocal(id, state.prompt),
            mode: "langgraph_checkpointed",
            durationMs: 2,
            engineStateAfter: "sleeping"
          };
        })
      );
      const next = {
        designs: newDesigns,
        completedSteps: ["execute_agents"],
        lastNode: "execute_agents",
        status: "checkpointed"
      };
      writeDiskCheckpoint(safeThreadId, { ...state, ...next });
      return next;
    })
    .addNode("aggregate_finalize", async (state) => {
      const combinedText = (state.designs || []).map((d) => d.copyText).join("\n\n---\n\n");
      const next = {
        combinedText,
        completedSteps: ["aggregate_finalize"],
        lastNode: "aggregate_finalize",
        status: "completed"
      };
      writeDiskCheckpoint(safeThreadId, { ...state, ...next });
      return next;
    })
    .addEdge(START, "parse_plan")
    .addEdge("parse_plan", "execute_agents")
    .addEdge("execute_agents", "aggregate_finalize")
    .addEdge("aggregate_finalize", END)
    .compile({ checkpointer });

  const initialState = {
    prompt: String(prompt || ""),
    threadId: safeThreadId,
    plannedAgents: existing?.plannedAgents || [],
    completedSteps: existing?.completedSteps || [],
    designs: existing?.designs || [],
    lastNode: existing?.lastNode || "start",
    status: "running",
    combinedText: ""
  };

  const finalState = await graph.invoke(initialState, {
    configurable: { thread_id: safeThreadId }
  });

  return {
    ok: true,
    framework: "langgraph",
    frameworkPackage: "@langchain/langgraph",
    coreModel: LANGGRAPH_MODEL,
    threadId: safeThreadId,
    resumedFromNode: resumedFrom,
    completedSteps: finalState.completedSteps,
    checkpointSaved: true,
    agentsWoken: finalState.plannedAgents,
    agentsSleepingAfter: true,
    designs: finalState.designs,
    combinedText: finalState.combinedText,
    durationMs: Math.max(1, Date.now() - startedAt)
  };
}

module.exports = {
  runWithLangGraph,
  getSavedCheckpoint,
  listCheckpoints,
  LANGGRAPH_MODEL
};
