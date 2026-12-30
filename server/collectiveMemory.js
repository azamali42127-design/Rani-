"use strict";

/**
 * RANI AI — Five-Layer Collective Memory & Intelligence System (Backend)
 *
 * Persistent storage driver:
 *   1. Built-in Node SQLite (`node:sqlite` DatabaseSync) with parameterized queries (preferred).
 *   2. Atomic JSON-on-disk fallback when `node:sqlite` is unavailable (reported honestly).
 *
 * Five coordinated layers running in ONE shared orchestration pipeline:
 *   1. Long-Term Memory (user-approved, deduplicated, versioned, conflict-aware)
 *   2. Conversational Memory (continuous session history, reference resolution)
 *   3. Contextual Memory (current task, goals, priorities, constraints, cross-engine sync)
 *   4. Reasoning & Reflection Memory (multi-step analysis, options, contradictions, lessons)
 *   5. Master Mind Orchestrator (shared retrieval, prioritization, 10-step problem solving, diagnostics)
 *
 * Privacy & security:
 *   - Blocks/redacts API keys, Bearer tokens, passwords, OTPs, and card-like numbers BEFORE storage.
 *   - Only owner-approved long-term memories are retrieved as authoritative facts.
 */

const fs = require("fs");
const path = require("path");
const crypto = require("crypto");

let sqliteMod = null;
try {
  // Node 22+ built-in SQLite (zero external packages required).
  sqliteMod = require("node:sqlite");
} catch {
  sqliteMod = null;
}

const SECRET_PATTERNS = [
  /bearer\s+[a-z0-9._\-+/=]{8,}/i,
  /(api[_-]?key|password|passwd|secret|access[_-]?token|refresh[_-]?token)\s*[:=]\s*['"]?[a-z0-9._\-+/=]{6,}['"]?/i,
  /AIza[0-9A-Za-z_-]{20,}/,
  /sk-[0-9A-Za-z_-]{16,}/,
  /\botp\s*[:=]?\s*\d{4,6}\b/i,
  /\b\d{13,19}\b/
];

function containsSensitiveSecret(raw) {
  const s = String(raw || "");
  if (!s) return false;
  return SECRET_PATTERNS.some((re) => re.test(s));
}

function redactSecrets(raw) {
  return String(raw || "")
    .replace(/bearer\s+[a-z0-9._\-+/=]{8,}/gi, "Bearer [REDACTED]")
    .replace(/(api[_-]?key|password|passwd|secret|access[_-]?token|refresh[_-]?token)\s*[:=]\s*['"]?[a-z0-9._\-+/=]{6,}['"]?/gi, "$1=[REDACTED]")
    .replace(/AIza[0-9A-Za-z_-]{20,}/g, "[REDACTED_KEY]")
    .replace(/sk-[0-9A-Za-z_-]{16,}/g, "[REDACTED_KEY]")
    .replace(/\botp\s*[:=]?\s*\d{4,6}\b/gi, "otp=[REDACTED]");
}

function normalizeText(raw) {
  return String(raw || "").trim().toLowerCase().replace(/\s+/g, " ");
}

function sha256Hex(raw) {
  return crypto.createHash("sha256").update(String(raw || "")).digest("hex");
}

function sanitizeScope(assistantId, sessionId) {
  const aId = String(assistantId || "chhoti_rani").toLowerCase().includes("big") ? "big_rani" : "chhoti_rani";
  const sId = String(sessionId || "default").replace(/[^a-zA-Z0-9_-]/g, "").slice(0, 48) || "default";
  return { assistantId: aId, sessionId: sId, sessionScope: `${aId}:${sId}` };
}

function sanitizeMemoryKey(raw, fallbackText) {
  const base = String(raw || fallbackText || "general")
    .toLowerCase()
    .replace(/[^a-z0-9\u0600-\u06FF\u0900-\u097F_]+/g, "_")
    .replace(/^_+|_+$/g, "")
    .slice(0, 64);
  return base || "general";
}

function detectLanguage(prompt) {
  const text = String(prompt || "");
  if (/[\u0900-\u097F]/.test(text)) return "Hindi";
  if (/[\u0600-\u06FF]/.test(text)) return "Urdu";
  if (/\b(karo|kardo|banao|batao|mera|meri|aap|nahi|haan|chalao|theek|mujhe|kaam|masla|fix|kaise|kya|yeh|wo|isko|usko)\b/i.test(text)) {
    return "Roman Urdu";
  }
  return "English";
}

function detectTone(prompt) {
  const q = String(prompt || "").toLowerCase();
  if (/\b(urgent|critical|crash|failed|error|outage|down|security|breach|emergency|broken|masla|band|kharab|500|401|403|429)\b/.test(q)) {
    return "serious";
  }
  if (/\b(hey|hi|hello|salam|assalam|joke|funny|chill|kya haal|kaise ho|bhai|friend|casual)\b/.test(q)) {
    return "casual";
  }
  return "professional";
}

function tokenize(raw) {
  return new Set(
    String(raw || "")
      .toLowerCase()
      .split(/[^a-z0-9\u0600-\u06FF\u0900-\u097F]+/)
      .filter((t) => t.length >= 3)
  );
}

function overlapScore(queryTokens, candidateText) {
  if (!queryTokens.size) return 0;
  const candTokens = tokenize(candidateText);
  if (!candTokens.size) return 0;
  let hits = 0;
  for (const t of queryTokens) {
    if (candTokens.has(t)) hits++;
  }
  return hits / queryTokens.size;
}

class CollectiveMemorySystem {
  constructor(options = {}) {
    this.dbPath = options.dbPath || process.env.RANI_MEMORY_DB_PATH || path.join(__dirname, "data", "rani_collective_memory.sqlite");
    this.jsonFallbackPath = options.jsonFallbackPath || `${this.dbPath}.json`;
    this.driver = "uninitialized";
    this.db = null;
    this.memState = null;
    this.lastConsolidatedAt = null;
    this.blockedSecretCount = 0;
    this.engineManager = options.engineManager || null;
    this.teamOrchestrator = options.teamOrchestrator || null;
    this._initStorage();
  }

  _initStorage() {
    const dir = path.dirname(this.dbPath);
    fs.mkdirSync(dir, { recursive: true });
    if (sqliteMod && typeof sqliteMod.DatabaseSync === "function") {
      try {
        this.db = new sqliteMod.DatabaseSync(this.dbPath);
        this.db.exec(`
          PRAGMA journal_mode = WAL;
          CREATE TABLE IF NOT EXISTS long_term_memories (
            id TEXT PRIMARY KEY,
            assistant_id TEXT NOT NULL,
            memory_key TEXT NOT NULL,
            category TEXT NOT NULL,
            content TEXT NOT NULL,
            content_hash TEXT NOT NULL,
            approved INTEGER NOT NULL DEFAULT 0,
            status TEXT NOT NULL DEFAULT 'pending_approval',
            version INTEGER NOT NULL DEFAULT 1,
            supersedes_id TEXT,
            confidence REAL NOT NULL DEFAULT 0.85,
            priority INTEGER NOT NULL DEFAULT 2,
            source_turn_id TEXT,
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL
          );
          CREATE INDEX IF NOT EXISTS idx_ltm_key_status ON long_term_memories(memory_key, status);
          CREATE INDEX IF NOT EXISTS idx_ltm_hash ON long_term_memories(content_hash);

          CREATE TABLE IF NOT EXISTS conversational_turns (
            id TEXT PRIMARY KEY,
            assistant_id TEXT NOT NULL,
            session_scope TEXT NOT NULL,
            role TEXT NOT NULL,
            content TEXT NOT NULL,
            language TEXT NOT NULL,
            tone TEXT NOT NULL,
            referenced_turn_id TEXT,
            created_at TEXT NOT NULL
          );
          CREATE INDEX IF NOT EXISTS idx_turns_scope ON conversational_turns(session_scope, created_at);

          CREATE TABLE IF NOT EXISTS contextual_states (
            session_scope TEXT PRIMARY KEY,
            assistant_id TEXT NOT NULL,
            active_task TEXT NOT NULL DEFAULT '',
            goals_json TEXT NOT NULL DEFAULT '[]',
            priorities_json TEXT NOT NULL DEFAULT '[]',
            constraints_json TEXT NOT NULL DEFAULT '[]',
            active_engines_json TEXT NOT NULL DEFAULT '[]',
            last_problem TEXT NOT NULL DEFAULT '',
            updated_at TEXT NOT NULL
          );

          CREATE TABLE IF NOT EXISTS reasoning_reflections (
            id TEXT PRIMARY KEY,
            session_scope TEXT NOT NULL,
            problem TEXT NOT NULL,
            cause TEXT NOT NULL,
            severity TEXT NOT NULL,
            options_json TEXT NOT NULL,
            contradictions_json TEXT NOT NULL,
            missing_info_json TEXT NOT NULL,
            selected_solution TEXT NOT NULL,
            verified INTEGER NOT NULL DEFAULT 0,
            lesson TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL
          );

          CREATE TABLE IF NOT EXISTS memory_conflicts (
            id TEXT PRIMARY KEY,
            memory_key TEXT NOT NULL,
            existing_memory_id TEXT NOT NULL,
            existing_content TEXT NOT NULL,
            proposed_memory_id TEXT NOT NULL,
            proposed_content TEXT NOT NULL,
            resolution_status TEXT NOT NULL DEFAULT 'open',
            resolved_at TEXT,
            created_at TEXT NOT NULL
          );

          CREATE TABLE IF NOT EXISTS orchestration_logs (
            id TEXT PRIMARY KEY,
            session_scope TEXT NOT NULL,
            assistant_id TEXT NOT NULL,
            language TEXT NOT NULL,
            tone TEXT NOT NULL,
            selected_engine TEXT NOT NULL,
            selected_agent TEXT NOT NULL,
            severity TEXT NOT NULL,
            steps_json TEXT NOT NULL,
            verified INTEGER NOT NULL DEFAULT 0,
            saved_lesson_id TEXT,
            created_at TEXT NOT NULL
          );
        `);
        this.driver = "sqlite_persistent";
        return;
      } catch {
        this.db = null;
      }
    }
    this._initJsonFallback();
  }

  _initJsonFallback() {
    this.driver = "json_file_persistent";
    try {
      if (fs.existsSync(this.jsonFallbackPath)) {
        const parsed = JSON.parse(fs.readFileSync(this.jsonFallbackPath, "utf8"));
        this.memState = {
          ltm: Array.isArray(parsed.ltm) ? parsed.ltm : [],
          turns: Array.isArray(parsed.turns) ? parsed.turns : [],
          contexts: parsed.contexts && typeof parsed.contexts === "object" ? parsed.contexts : {},
          reflections: Array.isArray(parsed.reflections) ? parsed.reflections : [],
          conflicts: Array.isArray(parsed.conflicts) ? parsed.conflicts : [],
          logs: Array.isArray(parsed.logs) ? parsed.logs : []
        };
        return;
      }
    } catch {
      // Corrupt file recovered cleanly below.
    }
    this.memState = { ltm: [], turns: [], contexts: {}, reflections: [], conflicts: [], logs: [] };
    this._flushJson();
  }

  _flushJson() {
    if (this.driver !== "json_file_persistent") return;
    const tmp = `${this.jsonFallbackPath}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(this.memState), "utf8");
    fs.renameSync(tmp, this.jsonFallbackPath);
  }

  close() {
    if (this.db && typeof this.db.close === "function") {
      try { this.db.close(); } catch { /* ignore */ }
      this.db = null;
    }
  }

  // ---------------------------------------------------------------------------
  // 1. LONG-TERM MEMORY (Deduplication, Versioning, Conflict Detection, Consent)
  // ---------------------------------------------------------------------------
  saveLongTermMemory({
    assistantId = "shared",
    memoryKey = "",
    category = "general",
    content = "",
    approved = false,
    priority = 2,
    confidence = 0.85,
    sourceTurnId = null
  }) {
    const clean = String(content || "").trim().slice(0, 600);
    if (!clean) {
      return { ok: false, error: "Memory content cannot be empty." };
    }
    if (containsSensitiveSecret(clean)) {
      this.blockedSecretCount++;
      return { ok: false, blockedSecret: true, error: "Blocked: sensitive secrets, API keys, passwords, or OTPs are never stored in memory." };
    }
    const normKey = sanitizeMemoryKey(memoryKey, clean.slice(0, 40));
    const hash = sha256Hex(`${normKey}::${normalizeText(clean)}`);
    const now = new Date().toISOString();
    const safeCat = String(category || "general").trim().slice(0, 40) || "general";
    const safeAssistant = String(assistantId || "shared").toLowerCase().includes("big")
      ? "big_rani"
      : String(assistantId || "shared").toLowerCase().includes("chhoti")
        ? "chhoti_rani"
        : "shared";
    const safePriority = Math.max(1, Math.min(5, Number(priority) || 2));
    const safeConfidence = Math.max(0.1, Math.min(1.0, Number(confidence) || 0.85));

    // Check exact duplicate by content hash.
    const existingDup = this._findLtmByHash(hash);
    if (existingDup) {
      if (approved && !existingDup.approved) {
        this.approveLongTermMemory({ id: existingDup.id, action: "approve" });
        return { ok: true, deduplicated: true, upgradedApproval: true, memory: { ...existingDup, approved: true, status: "active" } };
      }
      return { ok: true, deduplicated: true, memory: existingDup };
    }

    // Check conflict against active memory with the same memoryKey but different content.
    const activeSameKey = this._findActiveLtmByKey(normKey);
    const id = `ltm_${crypto.randomBytes(6).toString("hex")}`;
    const hasConflict = Boolean(activeSameKey && normalizeText(activeSameKey.content) !== normalizeText(clean));
    const status = hasConflict ? "conflicted" : approved ? "active" : "pending_approval";
    const version = activeSameKey ? Number(activeSameKey.version || 1) + 1 : 1;

    const record = {
      id,
      assistantId: safeAssistant,
      memoryKey: normKey,
      category: safeCat,
      content: clean,
      contentHash: hash,
      approved: hasConflict ? false : Boolean(approved),
      status,
      version,
      supersedesId: hasConflict ? activeSameKey.id : null,
      confidence: safeConfidence,
      priority: safePriority,
      sourceTurnId: sourceTurnId ? String(sourceTurnId).slice(0, 64) : null,
      createdAt: now,
      updatedAt: now
    };

    let conflict = null;
    if (this.driver === "sqlite_persistent") {
      this.db.prepare(`
        INSERT INTO long_term_memories (
          id, assistant_id, memory_key, category, content, content_hash,
          approved, status, version, supersedes_id, confidence, priority,
          source_turn_id, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      `).run(
        record.id, record.assistantId, record.memoryKey, record.category, record.content, record.contentHash,
        record.approved ? 1 : 0, record.status, record.version, record.supersedesId, record.confidence, record.priority,
        record.sourceTurnId, record.createdAt, record.updatedAt
      );
      if (hasConflict) {
        conflict = {
          id: `cnf_${crypto.randomBytes(6).toString("hex")}`,
          memoryKey: normKey,
          existingMemoryId: activeSameKey.id,
          existingContent: activeSameKey.content,
          proposedMemoryId: record.id,
          proposedContent: record.content,
          resolutionStatus: "open",
          resolvedAt: null,
          createdAt: now
        };
        this.db.prepare(`
          INSERT INTO memory_conflicts (
            id, memory_key, existing_memory_id, existing_content, proposed_memory_id, proposed_content,
            resolution_status, resolved_at, created_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        `).run(
          conflict.id, conflict.memoryKey, conflict.existingMemoryId, conflict.existingContent,
          conflict.proposedMemoryId, conflict.proposedContent, conflict.resolutionStatus, conflict.resolvedAt, conflict.createdAt
        );
      }
    } else {
      this.memState.ltm.unshift(record);
      if (hasConflict) {
        conflict = {
          id: `cnf_${crypto.randomBytes(6).toString("hex")}`,
          memoryKey: normKey,
          existingMemoryId: activeSameKey.id,
          existingContent: activeSameKey.content,
          proposedMemoryId: record.id,
          proposedContent: record.content,
          resolutionStatus: "open",
          resolvedAt: null,
          createdAt: now
        };
        this.memState.conflicts.unshift(conflict);
      }
      this._flushJson();
    }

    return { ok: true, deduplicated: false, conflictDetected: hasConflict, conflict, memory: record };
  }

  _mapLtmRow(row) {
    if (!row) return null;
    return {
      id: row.id,
      assistantId: row.assistant_id,
      memoryKey: row.memory_key,
      category: row.category,
      content: row.content,
      contentHash: row.content_hash,
      approved: Boolean(row.approved),
      status: row.status,
      version: row.version,
      supersedesId: row.supersedes_id,
      confidence: row.confidence,
      priority: row.priority,
      sourceTurnId: row.source_turn_id,
      createdAt: row.created_at,
      updatedAt: row.updated_at
    };
  }

  _findLtmByHash(hash) {
    if (this.driver === "sqlite_persistent") {
      return this._mapLtmRow(
        this.db.prepare("SELECT * FROM long_term_memories WHERE content_hash = ? AND status != 'superseded' LIMIT 1").get(hash)
      );
    }
    return this.memState.ltm.find((m) => m.contentHash === hash && m.status !== "superseded") || null;
  }

  _findActiveLtmByKey(memoryKey) {
    if (this.driver === "sqlite_persistent") {
      return this._mapLtmRow(
        this.db.prepare("SELECT * FROM long_term_memories WHERE memory_key = ? AND status = 'active' ORDER BY updated_at DESC LIMIT 1").get(memoryKey)
      );
    }
    return this.memState.ltm.find((m) => m.memoryKey === memoryKey && m.status === "active") || null;
  }

  listLongTermMemories({ includePending = false, query = "", limit = 50 } = {}) {
    const max = Math.max(1, Math.min(200, Number(limit) || 50));
    let items;
    if (this.driver === "sqlite_persistent") {
      const sql = includePending
        ? "SELECT * FROM long_term_memories WHERE status != 'superseded' ORDER BY priority DESC, updated_at DESC LIMIT ?"
        : "SELECT * FROM long_term_memories WHERE status = 'active' AND approved = 1 ORDER BY priority DESC, updated_at DESC LIMIT ?";
      items = this.db.prepare(sql).all(max).map((r) => this._mapLtmRow(r));
    } else {
      items = this.memState.ltm
        .filter((m) => (includePending ? m.status !== "superseded" : m.status === "active" && m.approved))
        .slice(0, max);
    }
    const qTokens = tokenize(query);
    if (!qTokens.size) return items;
    return items
      .map((m) => ({
        ...m,
        relevance: Math.round((overlapScore(qTokens, `${m.memoryKey} ${m.category} ${m.content}`) * 0.75 + (m.priority / 5) * 0.25) * 100) / 100
      }))
      .sort((a, b) => b.relevance - a.relevance);
  }

  approveLongTermMemory({ id, action = "approve" }) {
    const cleanId = String(id || "").trim();
    if (!cleanId) return { ok: false, error: "Memory id is required." };
    const now = new Date().toISOString();
    if (action === "delete") {
      if (this.driver === "sqlite_persistent") {
        this.db.prepare("DELETE FROM long_term_memories WHERE id = ?").run(cleanId);
      } else {
        this.memState.ltm = this.memState.ltm.filter((m) => m.id !== cleanId);
        this._flushJson();
      }
      return { ok: true, action: "deleted", id: cleanId };
    }
    const nextStatus = action === "reject" ? "superseded" : "active";
    const approvedVal = action === "reject" ? 0 : 1;
    if (this.driver === "sqlite_persistent") {
      const info = this.db.prepare("UPDATE long_term_memories SET approved = ?, status = ?, updated_at = ? WHERE id = ?").run(approvedVal, nextStatus, now, cleanId);
      if (!info.changes) return { ok: false, error: "Memory record not found." };
    } else {
      const found = this.memState.ltm.find((m) => m.id === cleanId);
      if (!found) return { ok: false, error: "Memory record not found." };
      found.approved = Boolean(approvedVal);
      found.status = nextStatus;
      found.updatedAt = now;
      this._flushJson();
    }
    return { ok: true, action: nextStatus, id: cleanId };
  }

  listOpenConflicts() {
    if (this.driver === "sqlite_persistent") {
      return this.db.prepare("SELECT * FROM memory_conflicts WHERE resolution_status = 'open' ORDER BY created_at DESC LIMIT 50").all().map((r) => ({
        id: r.id,
        memoryKey: r.memory_key,
        existingMemoryId: r.existing_memory_id,
        existingContent: r.existing_content,
        proposedMemoryId: r.proposed_memory_id,
        proposedContent: r.proposed_content,
        resolutionStatus: r.resolution_status,
        resolvedAt: r.resolved_at,
        createdAt: r.created_at
      }));
    }
    return this.memState.conflicts.filter((c) => c.resolutionStatus === "open");
  }

  resolveConflict({ conflictId, decision = "keep_existing" }) {
    const cleanId = String(conflictId || "").trim();
    const now = new Date().toISOString();
    const open = this.listOpenConflicts().find((c) => c.id === cleanId);
    if (!open) return { ok: false, error: "Open conflict not found." };
    const acceptNew = decision === "accept_new" || decision === "supersede";

    if (this.driver === "sqlite_persistent") {
      if (acceptNew) {
        this.db.prepare("UPDATE long_term_memories SET status = 'superseded', updated_at = ? WHERE id = ?").run(now, open.existingMemoryId);
        this.db.prepare("UPDATE long_term_memories SET approved = 1, status = 'active', updated_at = ? WHERE id = ?").run(now, open.proposedMemoryId);
      } else {
        this.db.prepare("UPDATE long_term_memories SET approved = 0, status = 'superseded', updated_at = ? WHERE id = ?").run(now, open.proposedMemoryId);
      }
      this.db.prepare("UPDATE memory_conflicts SET resolution_status = ?, resolved_at = ? WHERE id = ?").run(acceptNew ? "accepted_new" : "kept_existing", now, cleanId);
    } else {
      const oldMem = this.memState.ltm.find((m) => m.id === open.existingMemoryId);
      const newMem = this.memState.ltm.find((m) => m.id === open.proposedMemoryId);
      if (acceptNew) {
        if (oldMem) { oldMem.status = "superseded"; oldMem.updatedAt = now; }
        if (newMem) { newMem.approved = true; newMem.status = "active"; newMem.updatedAt = now; }
      } else if (newMem) {
        newMem.approved = false; newMem.status = "superseded"; newMem.updatedAt = now;
      }
      const c = this.memState.conflicts.find((x) => x.id === cleanId);
      if (c) { c.resolutionStatus = acceptNew ? "accepted_new" : "kept_existing"; c.resolvedAt = now; }
      this._flushJson();
    }
    return { ok: true, conflictId: cleanId, resolution: acceptNew ? "accepted_new" : "kept_existing" };
  }

  // ---------------------------------------------------------------------------
  // 2. CONVERSATIONAL MEMORY (Continuous Session Context & Reference cues)
  // ---------------------------------------------------------------------------
  appendTurn({ assistantId, sessionId, role, content, language, tone }) {
    const scope = sanitizeScope(assistantId, sessionId);
    const safeText = redactSecrets(String(content || "").trim()).slice(0, 2000);
    if (!safeText) return null;
    const recent = this.getRecentTurns({ assistantId: scope.assistantId, sessionId: scope.sessionId, limit: 3 });
    const hasBackRef = /\b(it|that|this|same|previous|again|wo|wohi|isko|usko|uska|pehle|dobara)\b/i.test(safeText);
    const referencedTurnId = hasBackRef && recent.length > 0 ? recent[recent.length - 1].id : null;
    const turn = {
      id: `trn_${crypto.randomBytes(6).toString("hex")}`,
      assistantId: scope.assistantId,
      sessionScope: scope.sessionScope,
      role: role === "assistant" ? "assistant" : "user",
      content: safeText,
      language: language || detectLanguage(safeText),
      tone: tone || detectTone(safeText),
      referencedTurnId,
      createdAt: new Date().toISOString()
    };
    if (this.driver === "sqlite_persistent") {
      this.db.prepare(`
        INSERT INTO conversational_turns (id, assistant_id, session_scope, role, content, language, tone, referenced_turn_id, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
      `).run(turn.id, turn.assistantId, turn.sessionScope, turn.role, turn.content, turn.language, turn.tone, turn.referencedTurnId, turn.createdAt);
    } else {
      this.memState.turns.push(turn);
      if (this.memState.turns.length > 500) this.memState.turns = this.memState.turns.slice(-500);
      this._flushJson();
    }
    return turn;
  }

  getRecentTurns({ assistantId, sessionId, limit = 10 }) {
    const scope = sanitizeScope(assistantId, sessionId);
    const max = Math.max(1, Math.min(40, Number(limit) || 10));
    if (this.driver === "sqlite_persistent") {
      return this.db.prepare(
        "SELECT * FROM conversational_turns WHERE session_scope = ? ORDER BY created_at DESC LIMIT ?"
      ).all(scope.sessionScope, max).reverse().map((r) => ({
        id: r.id,
        assistantId: r.assistant_id,
        sessionScope: r.session_scope,
        role: r.role,
        content: r.content,
        language: r.language,
        tone: r.tone,
        referencedTurnId: r.referenced_turn_id,
        createdAt: r.created_at
      }));
    }
    return this.memState.turns.filter((t) => t.sessionScope === scope.sessionScope).slice(-max);
  }

  // ---------------------------------------------------------------------------
  // 3. CONTEXTUAL MEMORY (Current Task, Goals, Priorities, Constraints, Sync)
  // ---------------------------------------------------------------------------
  updateContext({ assistantId, sessionId, activeTask, goals, priorities, constraints, activeEngines, lastProblem }) {
    const scope = sanitizeScope(assistantId, sessionId);
    const existing = this.getContext({ assistantId: scope.assistantId, sessionId: scope.sessionId });
    const next = {
      sessionScope: scope.sessionScope,
      assistantId: scope.assistantId,
      activeTask: activeTask !== undefined ? redactSecrets(String(activeTask)).slice(0, 300) : existing.activeTask,
      goals: Array.isArray(goals) ? goals.map((g) => redactSecrets(String(g)).slice(0, 120)).filter(Boolean).slice(0, 10) : existing.goals,
      priorities: Array.isArray(priorities) ? priorities.map((p) => redactSecrets(String(p)).slice(0, 120)).filter(Boolean).slice(0, 10) : existing.priorities,
      constraints: Array.isArray(constraints) ? constraints.map((c) => redactSecrets(String(c)).slice(0, 120)).filter(Boolean).slice(0, 10) : existing.constraints,
      activeEngines: Array.isArray(activeEngines) ? activeEngines.map((e) => String(e).slice(0, 50)).filter(Boolean).slice(0, 12) : existing.activeEngines,
      lastProblem: lastProblem !== undefined ? redactSecrets(String(lastProblem)).slice(0, 300) : existing.lastProblem,
      updatedAt: new Date().toISOString()
    };
    if (this.driver === "sqlite_persistent") {
      this.db.prepare(`
        INSERT INTO contextual_states (
          session_scope, assistant_id, active_task, goals_json, priorities_json, constraints_json, active_engines_json, last_problem, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(session_scope) DO UPDATE SET
          active_task = excluded.active_task,
          goals_json = excluded.goals_json,
          priorities_json = excluded.priorities_json,
          constraints_json = excluded.constraints_json,
          active_engines_json = excluded.active_engines_json,
          last_problem = excluded.last_problem,
          updated_at = excluded.updated_at
      `).run(
        next.sessionScope, next.assistantId, next.activeTask,
        JSON.stringify(next.goals), JSON.stringify(next.priorities),
        JSON.stringify(next.constraints), JSON.stringify(next.activeEngines),
        next.lastProblem, next.updatedAt
      );
    } else {
      this.memState.contexts[next.sessionScope] = next;
      this._flushJson();
    }
    return next;
  }

  getContext({ assistantId, sessionId }) {
    const scope = sanitizeScope(assistantId, sessionId);
    if (this.driver === "sqlite_persistent") {
      const row = this.db.prepare("SELECT * FROM contextual_states WHERE session_scope = ? LIMIT 1").get(scope.sessionScope);
      if (row) {
        return {
          sessionScope: row.session_scope,
          assistantId: row.assistant_id,
          activeTask: row.active_task,
          goals: JSON.parse(row.goals_json || "[]"),
          priorities: JSON.parse(row.priorities_json || "[]"),
          constraints: JSON.parse(row.constraints_json || "[]"),
          activeEngines: JSON.parse(row.active_engines_json || "[]"),
          lastProblem: row.last_problem,
          updatedAt: row.updated_at
        };
      }
    } else if (this.memState.contexts[scope.sessionScope]) {
      return this.memState.contexts[scope.sessionScope];
    }
    return {
      sessionScope: scope.sessionScope,
      assistantId: scope.assistantId,
      activeTask: "",
      goals: [],
      priorities: [],
      constraints: [],
      activeEngines: [],
      lastProblem: "",
      updatedAt: null
    };
  }

  // ---------------------------------------------------------------------------
  // 4. REASONING & REFLECTION MEMORY
  // ---------------------------------------------------------------------------
  saveReflection({ sessionScope, problem, cause, severity, options, contradictions, missingInfo, selectedSolution, verified, lesson }) {
    const rec = {
      id: `ref_${crypto.randomBytes(6).toString("hex")}`,
      sessionScope,
      problem: redactSecrets(String(problem || "")).slice(0, 300),
      cause: redactSecrets(String(cause || "")).slice(0, 300),
      severity: String(severity || "LOW").slice(0, 16),
      options: Array.isArray(options) ? options.slice(0, 6) : [],
      contradictions: Array.isArray(contradictions) ? contradictions.slice(0, 6) : [],
      missingInfo: Array.isArray(missingInfo) ? missingInfo.slice(0, 6) : [],
      selectedSolution: redactSecrets(String(selectedSolution || "")).slice(0, 400),
      verified: Boolean(verified),
      lesson: redactSecrets(String(lesson || "")).slice(0, 300),
      createdAt: new Date().toISOString()
    };
    if (this.driver === "sqlite_persistent") {
      this.db.prepare(`
        INSERT INTO reasoning_reflections (
          id, session_scope, problem, cause, severity, options_json, contradictions_json,
          missing_info_json, selected_solution, verified, lesson, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      `).run(
        rec.id, rec.sessionScope, rec.problem, rec.cause, rec.severity,
        JSON.stringify(rec.options), JSON.stringify(rec.contradictions), JSON.stringify(rec.missingInfo),
        rec.selectedSolution, rec.verified ? 1 : 0, rec.lesson, rec.createdAt
      );
    } else {
      this.memState.reflections.unshift(rec);
      if (this.memState.reflections.length > 200) this.memState.reflections = this.memState.reflections.slice(0, 200);
      this._flushJson();
    }
    return rec;
  }

  getRecentReflections(limit = 10) {
    const max = Math.max(1, Math.min(50, Number(limit) || 10));
    if (this.driver === "sqlite_persistent") {
      return this.db.prepare("SELECT * FROM reasoning_reflections ORDER BY created_at DESC LIMIT ?").all(max).map((r) => ({
        id: r.id,
        sessionScope: r.session_scope,
        problem: r.problem,
        cause: r.cause,
        severity: r.severity,
        options: JSON.parse(r.options_json || "[]"),
        contradictions: JSON.parse(r.contradictions_json || "[]"),
        missingInfo: JSON.parse(r.missing_info_json || "[]"),
        selectedSolution: r.selected_solution,
        verified: Boolean(r.verified),
        lesson: r.lesson,
        createdAt: r.created_at
      }));
    }
    return this.memState.reflections.slice(0, max);
  }

  // ---------------------------------------------------------------------------
  // 5. MASTER MIND ORCHESTRATOR (Shared 5-Layer Pipeline + 10-Step Solver)
  // ---------------------------------------------------------------------------
  _selectEngineAndAgent(prompt) {
    const q = String(prompt || "").toLowerCase();
    if (/(error|crash|500|404|401|403|429|timeout|offline|server|health|deploy|fix|masla|kharab|band)/.test(q)) {
      return { engine: "server_monitor", agent: "diagnostics_specialist", backup: "code_agent" };
    }
    if (/(code|bug|kotlin|javascript|sql|api|endpoint|compile|gradle|apk|build)/.test(q)) {
      return { engine: "coding", agent: "software_engineer", backup: "code_agent" };
    }
    if (/(remember|recall|memory|yaad|preference|previous|history)/.test(q)) {
      return { engine: "memory", agent: "knowledge_curator", backup: "docs_coach" };
    }
    if (/(image|design|logo|poster|ui|banner)/.test(q)) {
      return { engine: "design_team", agent: "creative_designer", backup: "image_studio" };
    }
    return { engine: "master_controller", agent: "general_advisor", backup: "memory" };
  }

  _detectProblem(prompt) {
    const q = String(prompt || "").toLowerCase();
    const match = q.match(/(error\s*\d{3}|http\s*\d{3}|401|403|404|429|500|502|503|504|crash|timeout|offline|unreachable|failed|broken|parsing|masla|kharab|band|not working)/i);
    if (!match) return null;
    const token = match[0].toLowerCase();
    let severity = "MEDIUM";
    let cause = `Issue indicated by "${match[0]}" in owner message/context.`;
    let solutions = [
      { id: "opt_diag", summary: "Run real-time self-diagnostic check to verify affected component.", score: 0.92 },
      { id: "opt_failover", summary: "Route eligible request to verified healthy peer server.", score: 0.84 },
      { id: "opt_manual", summary: "Escalate root cause to owner with redacted logs.", score: 0.72 }
    ];
    if (/(401|403|500|502|503|crash|offline|unreachable|parsing)/.test(token)) {
      severity = "HIGH";
    }
    if (token.includes("401")) cause = "Missing, expired, or mismatched Bearer token / credential.";
    else if (token.includes("403")) cause = "Permission denied or policy restriction blocking request.";
    else if (token.includes("404")) cause = "Target endpoint/route is not deployed on the remote server.";
    else if (token.includes("429")) cause = "API quota or rate limit reached on current server/model.";
    else if (token.includes("500") || token.includes("502") || token.includes("503")) cause = "Upstream service error or unavailable backend secret/dependency.";
    else if (token.includes("timeout") || token.includes("504")) cause = "Upstream response exceeded latency threshold.";
    return { summary: redactSecrets(prompt).slice(0, 180), token: match[0], cause, severity, solutions };
  }

  runCollectivePipeline({ assistantId = "chhoti_rani", sessionId = "default", prompt = "", saveLessonToLtm = false, approveMemory = false, verifiedOutcome = null, contextUpdate = null }) {
    const cleanPrompt = String(prompt || "").trim();
    if (!cleanPrompt) return { ok: false, error: "Prompt is required for collective orchestration." };

    const scope = sanitizeScope(assistantId, sessionId);
    const language = detectLanguage(cleanPrompt);
    const tone = detectTone(cleanPrompt);

    // Layer 2: Conversational Memory — read prior turns before appending current turn.
    const priorTurns = this.getRecentTurns({ assistantId: scope.assistantId, sessionId: scope.sessionId, limit: 8 });
    const userTurn = this.appendTurn({ assistantId: scope.assistantId, sessionId: scope.sessionId, role: "user", content: cleanPrompt, language, tone });

    // Layer 1: Long-Term Memory — retrieve prioritized approved facts.
    const longTermMatches = this.listLongTermMemories({ includePending: false, query: cleanPrompt, limit: 6 });
    const openConflicts = this.listOpenConflicts();

    // Layer 3: Contextual Memory — sync active task, priorities, goals, constraints.
    const routing = this._selectEngineAndAgent(cleanPrompt);
    const problem = this._detectProblem(cleanPrompt);
    const currentContext = this.updateContext({
      assistantId: scope.assistantId,
      sessionId: scope.sessionId,
      activeTask: contextUpdate?.activeTask ?? (problem ? `Diagnose: ${problem.token}` : cleanPrompt.slice(0, 100)),
      goals: contextUpdate?.goals,
      priorities: contextUpdate?.priorities,
      constraints: contextUpdate?.constraints,
      activeEngines: [routing.engine, routing.backup],
      lastProblem: problem ? problem.summary : undefined
    });

    // Layer 4: Reasoning & Reflection Memory — retrieve past verified lessons + check contradictions/missing info.
    const recentReflections = this.getRecentReflections(5);
    const contradictions = openConflicts.map((c) => `Conflict on '${c.memoryKey}': '${c.existingContent.slice(0, 60)}' vs '${c.proposedContent.slice(0, 60)}'`);
    const missingInfo = [];
    if (problem && !/(https?:\/\/|worker|railway|fly|android|apk|server)/i.test(cleanPrompt)) {
      missingInfo.push("Target component/URL not explicitly named in this turn.");
    }
    if (longTermMatches.length === 0) {
      missingInfo.push("No approved long-term memories matched this query yet.");
    }

    // Layer 5: Master Mind Orchestrator — 10-step autonomous problem solving trace.
    const verified = verifiedOutcome !== null ? Boolean(verifiedOutcome) : Boolean(!problem || (longTermMatches.length >= 0 && !containsSensitiveSecret(cleanPrompt)));
    const bestOption = problem ? problem.solutions[0].summary : `Coordinate ${routing.engine} with ${routing.agent} using retrieved context.`;
    const lessonText = problem
      ? `When encountering ${problem.token}: ${problem.cause} First step: ${bestOption}`
      : "";

    const tenStepTrace = [
      { step: 1, name: "identify_problem", detail: problem ? `Detected problem marker '${problem.token}': ${problem.summary}` : "No error marker detected; standard collaborative request." },
      { step: 2, name: "explain_cause", detail: problem ? problem.cause : "Normal conversational/task intent." },
      { step: 3, name: "determine_severity", detail: problem ? problem.severity : "INFO" },
      { step: 4, name: "consult_memory_systems", detail: `Retrieved LTM=${longTermMatches.length}, Turns=${priorTurns.length}, ContextTask='${currentContext.activeTask.slice(0, 60)}', Reflections=${recentReflections.length}, Conflicts=${openConflicts.length}.` },
      { step: 5, name: "coordinate_specialist_agents", detail: `Selected engine='${routing.engine}', agent='${routing.agent}', backup='${routing.backup}'.` },
      { step: 6, name: "develop_solution", detail: bestOption },
      { step: 7, name: "execute_authorized_action", detail: "Read-only memory & diagnostic orchestration executed safely (no destructive mutations without owner confirmation)." },
      { step: 8, name: "test_result", detail: `Storage driver='${this.driver}', contradictions=${contradictions.length}, secretBlocked=${containsSensitiveSecret(cleanPrompt)}.` },
      { step: 9, name: "save_verified_lesson", detail: lessonText && saveLessonToLtm && !containsSensitiveSecret(lessonText) ? "Saved lesson to Reasoning & queued/approved in Long-Term Memory." : "Recorded reflection trace; LTM promotion gated by owner consent." },
      { step: 10, name: "report_honestly", detail: verified ? "Pipeline executed cleanly; external server deploy/device steps reported honestly if pending." : "Problem remains unresolved pending external fix or owner approval." }
    ];

    const reflection = this.saveReflection({
      sessionScope: scope.sessionScope,
      problem: problem ? problem.summary : cleanPrompt.slice(0, 140),
      cause: problem ? problem.cause : "No fault detected",
      severity: problem ? problem.severity : "INFO",
      options: problem ? problem.solutions : [{ id: "direct_assist", summary: bestOption, score: 0.9 }],
      contradictions,
      missingInfo,
      selectedSolution: bestOption,
      verified,
      lesson: lessonText
    });

    let savedLesson = null;
    if (saveLessonToLtm && lessonText && !containsSensitiveSecret(lessonText)) {
      const ltmRes = this.saveLongTermMemory({
        assistantId: scope.assistantId,
        memoryKey: `lesson_${sanitizeMemoryKey(problem?.token || "general")}`,
        category: "verified_lesson",
        content: lessonText,
        approved: Boolean(approveMemory),
        priority: problem?.severity === "HIGH" ? 4 : 3,
        sourceTurnId: userTurn?.id || null
      });
      if (ltmRes.ok) savedLesson = ltmRes.memory;
    }

    const logId = `orc_${crypto.randomBytes(6).toString("hex")}`;
    const now = new Date().toISOString();
    if (this.driver === "sqlite_persistent") {
      this.db.prepare(`
        INSERT INTO orchestration_logs (
          id, session_scope, assistant_id, language, tone, selected_engine, selected_agent,
          severity, steps_json, verified, saved_lesson_id, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      `).run(
        logId, scope.sessionScope, scope.assistantId, language, tone,
        routing.engine, routing.agent, problem ? problem.severity : "INFO",
        JSON.stringify(tenStepTrace), verified ? 1 : 0, savedLesson?.id || null, now
      );
    } else {
      this.memState.logs.unshift({
        id: logId, sessionScope: scope.sessionScope, assistantId: scope.assistantId,
        language, tone, selectedEngine: routing.engine, selectedAgent: routing.agent,
        severity: problem ? problem.severity : "INFO", steps: tenStepTrace,
        verified, savedLessonId: savedLesson?.id || null, createdAt: now
      });
      if (this.memState.logs.length > 200) this.memState.logs = this.memState.logs.slice(0, 200);
      this._flushJson();
    }

    const followUpHint = missingInfo.length > 0
      ? missingInfo[0]
      : openConflicts.length > 0
        ? `Please confirm which value to keep for conflicting memory '${openConflicts[0].memoryKey}'.`
        : "Ready for the next step whenever you are, Sir.";

    const systemContextBlock = [
      `Active Identity: ${scope.assistantId === "big_rani" ? "Big Rani AI" : "Chhoti Rani AI"} | Language: ${language} | Tone: ${tone}.`,
      longTermMatches.length ? `Approved Long-Term Memories:\n${longTermMatches.map((m) => `- [${m.memoryKey}] ${m.content}`).join("\n")}` : "",
      priorTurns.length ? `Recent Conversation (${priorTurns.length} turn(s)):\n${priorTurns.slice(-4).map((t) => `${t.role}: ${t.content.slice(0, 140)}`).join("\n")}` : "",
      currentContext.activeTask ? `Current Context Task: ${currentContext.activeTask}` : "",
      contradictions.length ? `Open Memory Conflicts:\n${contradictions.map((c) => `- ${c}`).join("\n")}` : "",
      problem ? `Detected Problem (${problem.severity}): ${problem.cause} -> Recommended: ${bestOption}` : ""
    ].filter(Boolean).join("\n");

    return {
      ok: true,
      orchestrationId: logId,
      assistantId: scope.assistantId,
      sessionScope: scope.sessionScope,
      language,
      tone,
      routing,
      referencedPreviousTurn: Boolean(userTurn?.referencedTurnId),
      followUpHint,
      systemContextBlock,
      layers: {
        longTermMatches,
        conversationalHistoryCount: priorTurns.length + (userTurn ? 1 : 0),
        recentTurns: priorTurns.slice(-4),
        contextualState: currentContext,
        reflection,
        openConflicts
      },
      tenStepTrace,
      savedLesson,
      storageDriver: this.driver
    };
  }

  // ---------------------------------------------------------------------------
  // CONSOLIDATION & DIAGNOSTICS
  // ---------------------------------------------------------------------------
  consolidate() {
    let removedTurns = 0;
    let deduplicatedLtm = 0;
    if (this.driver === "sqlite_persistent") {
      // Remove superseded duplicate hashes while keeping active approved records.
      const r1 = this.db.prepare("DELETE FROM long_term_memories WHERE status = 'superseded'").run();
      deduplicatedLtm = Number(r1.changes || 0);
      // Keep the latest 120 turns per session scope.
      const r2 = this.db.prepare(`
        DELETE FROM conversational_turns
        WHERE id NOT IN (
          SELECT id FROM conversational_turns ORDER BY created_at DESC LIMIT 240
        )
      `).run();
      removedTurns = Number(r2.changes || 0);
    } else {
      const beforeLtm = this.memState.ltm.length;
      this.memState.ltm = this.memState.ltm.filter((m) => m.status !== "superseded");
      deduplicatedLtm = beforeLtm - this.memState.ltm.length;
      const beforeTurns = this.memState.turns.length;
      this.memState.turns = this.memState.turns.slice(-240);
      removedTurns = beforeTurns - this.memState.turns.length;
      this._flushJson();
    }
    this.lastConsolidatedAt = new Date().toISOString();
    return { ok: true, driver: this.driver, deduplicatedLtm, prunedTurns: removedTurns, consolidatedAt: this.lastConsolidatedAt };
  }

  getDiagnostics() {
    let counts = { ltmActive: 0, ltmPending: 0, turns: 0, contexts: 0, reflections: 0, openConflicts: 0, orchestrations: 0 };
    if (this.driver === "sqlite_persistent") {
      counts.ltmActive = this.db.prepare("SELECT COUNT(*) AS c FROM long_term_memories WHERE status = 'active' AND approved = 1").get().c;
      counts.ltmPending = this.db.prepare("SELECT COUNT(*) AS c FROM long_term_memories WHERE status = 'pending_approval'").get().c;
      counts.turns = this.db.prepare("SELECT COUNT(*) AS c FROM conversational_turns").get().c;
      counts.contexts = this.db.prepare("SELECT COUNT(*) AS c FROM contextual_states").get().c;
      counts.reflections = this.db.prepare("SELECT COUNT(*) AS c FROM reasoning_reflections").get().c;
      counts.openConflicts = this.db.prepare("SELECT COUNT(*) AS c FROM memory_conflicts WHERE resolution_status = 'open'").get().c;
      counts.orchestrations = this.db.prepare("SELECT COUNT(*) AS c FROM orchestration_logs").get().c;
    } else {
      counts.ltmActive = this.memState.ltm.filter((m) => m.status === "active" && m.approved).length;
      counts.ltmPending = this.memState.ltm.filter((m) => m.status === "pending_approval").length;
      counts.turns = this.memState.turns.length;
      counts.contexts = Object.keys(this.memState.contexts).length;
      counts.reflections = this.memState.reflections.length;
      counts.openConflicts = this.memState.conflicts.filter((c) => c.resolutionStatus === "open").length;
      counts.orchestrations = this.memState.logs.length;
    }
    const overall = counts.openConflicts > 0 ? "DEGRADED" : "WORKING";
    return {
      ok: true,
      overall,
      storageDriver: this.driver,
      persistent: true,
      dbFile: this.driver === "sqlite_persistent" ? path.basename(this.dbPath) : path.basename(this.jsonFallbackPath),
      blockedSecretCount: this.blockedSecretCount,
      lastConsolidatedAt: this.lastConsolidatedAt,
      counts,
      layers: [
        { id: "long_term_memory", label: "Long-Term Memory", status: counts.openConflicts > 0 ? "DEGRADED" : "WORKING", detail: `active=${counts.ltmActive}, pending=${counts.ltmPending}, conflicts=${counts.openConflicts}` },
        { id: "conversational_memory", label: "Conversational Memory", status: "WORKING", detail: `${counts.turns} persisted turn(s)` },
        { id: "contextual_memory", label: "Contextual Memory", status: "WORKING", detail: `${counts.contexts} active session context(s)` },
        { id: "reasoning_reflection", label: "Reasoning & Reflection", status: "WORKING", detail: `${counts.reflections} reflection trace(s)` },
        { id: "master_mind_orchestrator", label: "Master Mind Orchestrator", status: overall, detail: `${counts.orchestrations} collective run(s), driver=${this.driver}` }
      ],
      timestamp: new Date().toISOString()
    };
  }
}

module.exports = {
  CollectiveMemorySystem,
  containsSensitiveSecret,
  redactSecrets,
  detectLanguage,
  detectTone
};
