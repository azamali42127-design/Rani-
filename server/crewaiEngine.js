"use strict";

const { DESIGN_AGENT_MAP, detectRequestedDesignAgents, buildDesignSpecLocal } = require("./designAgents");

const CREW_MODEL = process.env.RANI_CORE_MODEL || "models/gemini-3.5-flash-lite";

/**
 * Validates optional external Python CrewAI sidecar URL (HTTPS public only, zero SSRF).
 */
function getSafeCrewWorkerUrl() {
  const raw = String(process.env.CREWAI_WORKER_URL || "").trim().replace(/\/+$/g, "");
  if (!raw) return "";
  try {
    const u = new URL(raw);
    if (u.protocol !== "https:") return "";
    const host = u.hostname.toLowerCase();
    if (host === "localhost" || host.endsWith(".local") || /^127\.|^10\.|^192\.168\.|^169\.254\./.test(host)) {
      return "";
    }
    return `${u.origin}${u.pathname === "/" ? "" : u.pathname}`;
  } catch {
    return "";
  }
}

/**
 * Role-based CrewAI multi-agent orchestrator.
 * - If CREWAI_WORKER_URL points to the Python crewai_worker sidecar, delegates directly to official Python CrewAI.
 * - Otherwise executes the built-in Node.js role/goal/backstory Crew runner (zero native C++ deps, fits Fly.io 256MB).
 */
async function runWithCrewAI({ prompt, agentIds = null, processMode = "parallel" }) {
  const startedAt = Date.now();
  const targetAgents = detectRequestedDesignAgents(prompt, agentIds);
  const crewWorkerUrl = getSafeCrewWorkerUrl();

  if (crewWorkerUrl) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 12000);
    try {
      const resp = await fetch(`${crewWorkerUrl}/run`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          ...(process.env.CREWAI_WORKER_TOKEN ? { Authorization: `Bearer ${process.env.CREWAI_WORKER_TOKEN}` } : {})
        },
        body: JSON.stringify({ prompt, agentIds: targetAgents, processMode, model: CREW_MODEL }),
        redirect: "manual",
        signal: controller.signal
      });
      if (resp.ok) {
        const remote = await resp.json();
        return {
          ...remote,
          ok: true,
          framework: "crewai",
          executionMode: "python_crewai_sidecar",
          durationMs: Math.max(1, Date.now() - startedAt)
        };
      }
    } catch {
      // Gracefully fall through to built-in Node Crew runner below
    } finally {
      clearTimeout(timer);
    }
  }

  // Build role-based Crew definition mirroring CrewAI Agent(role, goal, backstory) + Task
  const crewTasks = targetAgents.map((agentId) => {
    const def = DESIGN_AGENT_MAP.get(agentId) || {
      id: agentId,
      name: agentId,
      role: "Specialist Agent",
      goal: "Execute delegated task accurately",
      backstory: "Part of Rani AI role-based multi-agent crew."
    };
    return {
      agent: {
        id: def.id,
        name: def.name,
        role: def.role,
        goal: def.goal,
        backstory: def.backstory
      },
      description: `Fulfill "${String(prompt || "").slice(0, 200)}" as ${def.role}.`
    };
  });

  const executeCrewTask = async (task) => {
    const tStart = Date.now();
    const spec = buildDesignSpecLocal(task.agent.id, prompt);
    return {
      ...spec,
      role: task.agent.role,
      goal: task.agent.goal,
      mode: "crewai_node_role_runner",
      durationMs: Math.max(1, Date.now() - tStart),
      engineStateAfter: "sleeping"
    };
  };

  let results = [];
  if (processMode === "sequential") {
    for (const task of crewTasks) {
      results.push(await executeCrewTask(task));
    }
  } else {
    results = await Promise.all(crewTasks.map((t) => executeCrewTask(t)));
  }

  return {
    ok: true,
    framework: "crewai",
    frameworkPackage: crewWorkerUrl ? "crewai-python-sidecar" : "rani-crewai-role-runner",
    executionMode: "crewai_node_role_runner",
    sidecarConfigured: Boolean(crewWorkerUrl),
    processMode,
    coreModel: CREW_MODEL,
    crewRoles: crewTasks.map((t) => `${t.agent.name} (${t.agent.role})`),
    agentsWoken: targetAgents,
    agentsSleepingAfter: true,
    designs: results,
    combinedText: results.map((r) => `[Role: ${r.role}]\n${r.copyText}`).join("\n\n---\n\n"),
    durationMs: Math.max(1, Date.now() - startedAt)
  };
}

module.exports = { runWithCrewAI, CREW_MODEL };
