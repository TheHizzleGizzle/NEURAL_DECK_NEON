import type {
  BrainstormSession,
  BriefFormat,
  CreativeSkill,
  DeckTuningConfig,
  DivergenceLevel,
  GraveyardEntry,
  IdeaCard,
  IdeaRatings,
  ReasoningPreset,
  SpliceOrigin,
  SynthesizedBrief,
  UiPreferences,
} from "../types/deck";
import {
  DEFAULT_OPENROUTER_MODEL,
  RETIRED_OPENROUTER_MODELS,
} from "../ai/openRouterCatalog";

export const MAX_BACKUP_BYTES = 5 * 1024 * 1024; // 5 MB safety cap
const HEX_COLOR_RE = /^#[0-9a-fA-F]{6}$/;

export interface ParsedBackupPayload {
  exportedAt: string | null;
  sessions: BrainstormSession[];
  customSkills: CreativeSkill[];
  tuning?: Partial<DeckTuningConfig>;
  uiPrefs?: Partial<UiPreferences>;
}

export interface BackupSummary {
  sessionCount: number;
  cardCount: number;
  customSkillCount: number;
  exportedAt: string | null;
}

export type BackupImportMode = "merge" | "replace";

export interface BackupMergeResult {
  sessions: BrainstormSession[];
  customSkills: CreativeSkill[];
  stats: {
    addedSessions: number;
    updatedSessions: number;
    addedSkills: number;
    totalSessions: number;
  };
}

function isPlainRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function safeString(value: unknown, fallback = "", maxLen = 12000): string {
  if (typeof value !== "string") return fallback;
  return value.length > maxLen ? value.slice(0, maxLen) : value;
}

function safeHexColor(value: unknown, fallback = "#00F0FF"): string {
  if (typeof value === "string" && HEX_COLOR_RE.test(value.trim())) {
    return value.trim().toUpperCase();
  }
  return fallback;
}

function safeTimestamp(value: unknown, fallback: number): number {
  return typeof value === "number" && Number.isFinite(value) && value > 0
    ? Math.floor(value)
    : fallback;
}

function clampInt(value: unknown, min: number, max: number, fallback: number): number {
  if (typeof value !== "number" || !Number.isFinite(value)) return fallback;
  return Math.max(min, Math.min(max, Math.round(value)));
}

function sanitizeRatings(raw: unknown): IdeaRatings | undefined {
  if (!isPlainRecord(raw)) return undefined;
  const impact = clampInt(raw.impact, 1, 5, 0);
  const effort = clampInt(raw.effort, 1, 5, 0);
  if (impact < 1 || effort < 1) return undefined;
  return { impact, effort };
}

function sanitizeSpliceOrigins(raw: unknown): SpliceOrigin[] | undefined {
  if (!Array.isArray(raw) || raw.length === 0) return undefined;
  const origins: SpliceOrigin[] = [];
  for (const item of raw.slice(0, 12)) {
    if (!isPlainRecord(item)) continue;
    const id = safeString(item.id, "", 120).trim();
    const title = safeString(item.title, "", 200).trim();
    if (id && title) origins.push({ id, title });
  }
  return origins.length > 0 ? origins : undefined;
}

function sanitizeCard(raw: unknown, now: number): IdeaCard | null {
  if (!isPlainRecord(raw)) return null;
  const id = safeString(raw.id, "", 120).trim();
  const title = safeString(raw.title, "", 240).trim();
  const summary = safeString(raw.summary, "", 2400).trim();
  if (!id || !title) return null;

  const parentIdRaw = raw.parentId;
  const parentId =
    typeof parentIdRaw === "string" && parentIdRaw.trim().length > 0
      ? parentIdRaw.trim().slice(0, 120)
      : null;

  const tags = Array.isArray(raw.tags)
    ? Array.from(
        new Set(
          raw.tags
            .filter((t): t is string => typeof t === "string")
            .map((t) =>
              t
                .trim()
                .replace(/^#+/, "")
                .toLowerCase()
                .replace(/\s+/g, "-")
                .slice(0, 40)
            )
            .filter(Boolean)
        )
      ).slice(0, 12)
    : [];

  const card: IdeaCard = {
    id,
    parentId,
    depth: clampInt(raw.depth, 0, 12, parentId ? 1 : 0),
    title,
    summary: summary || title,
    rationale: safeString(raw.rationale, "", 2400).trim(),
    skillBadge: safeString(raw.skillBadge, "IMPORTED", 40).trim() || "IMPORTED",
    accentColor: safeHexColor(raw.accentColor, "#00F0FF"),
    tags,
    starred: Boolean(raw.starred),
    collapsed: Boolean(raw.collapsed),
    createdAt: safeTimestamp(raw.createdAt, now),
    author: raw.author === "human" ? "human" : "ai",
  };

  const splicedFrom = sanitizeSpliceOrigins(raw.splicedFrom);
  if (splicedFrom) card.splicedFrom = splicedFrom;

  const steeringNote = safeString(raw.steeringNote, "", 400).trim();
  if (steeringNote) card.steeringNote = steeringNote;

  const ratings = sanitizeRatings(raw.ratings);
  if (ratings) card.ratings = ratings;

  return card;
}

function sanitizeGraveyardEntry(raw: unknown, now: number): GraveyardEntry | null {
  if (!isPlainRecord(raw)) return null;
  const id = safeString(raw.id, "", 120).trim();
  const reasonTag = safeString(raw.reasonTag, "", 80).trim();
  const antiPatternRule = safeString(raw.antiPatternRule, "", 600).trim();
  if (!id || (!reasonTag && !antiPatternRule)) return null;

  const archivedCard = sanitizeCard(raw.archivedCard, now);
  const archivedSubtree = Array.isArray(raw.archivedSubtree)
    ? raw.archivedSubtree
        .map((c) => sanitizeCard(c, now))
        .filter((c): c is IdeaCard => c !== null)
        .slice(0, 100)
    : undefined;

  return {
    id,
    reasonTag: reasonTag || "ANTI-PATTERN",
    antiPatternRule: antiPatternRule || reasonTag,
    activeInPrompts:
      typeof raw.activeInPrompts === "boolean" ? raw.activeInPrompts : true,
    banishedAt: safeTimestamp(raw.banishedAt, now),
    archivedCard,
    ...(archivedSubtree && archivedSubtree.length > 0 ? { archivedSubtree } : {}),
  };
}

function sanitizeBrief(raw: unknown, now: number): SynthesizedBrief | null {
  if (!isPlainRecord(raw)) return null;
  const formatVal = raw.format;
  const format: BriefFormat =
    formatVal === "mvp_48h" ||
    formatVal === "product_spec" ||
    formatVal === "tradeoff_matrix"
      ? formatVal
      : "mvp_48h";
  const title = safeString(raw.title, "", 240).trim();
  const verdict = safeString(raw.verdict, "", 1200).trim();
  if (!title || !verdict) return null;

  const sections = Array.isArray(raw.sections)
    ? raw.sections
        .filter(isPlainRecord)
        .map((sec) => ({
          heading: safeString(sec.heading, "", 180).trim(),
          body: safeString(sec.body, "", 3000).trim(),
        }))
        .filter((sec) => sec.heading && sec.body)
        .slice(0, 12)
    : [];

  const nextActions = Array.isArray(raw.nextActions)
    ? raw.nextActions
        .filter((a): a is string => typeof a === "string")
        .map((a) => a.trim().slice(0, 300))
        .filter(Boolean)
        .slice(0, 12)
    : [];

  const sourceCardTitles = Array.isArray(raw.sourceCardTitles)
    ? raw.sourceCardTitles
        .filter((t): t is string => typeof t === "string")
        .map((t) => t.trim().slice(0, 200))
        .filter(Boolean)
        .slice(0, 24)
    : [];

  return {
    format,
    title,
    verdict,
    sections,
    nextActions,
    sourceCardTitles,
    generatedAt: safeTimestamp(raw.generatedAt, now),
  };
}

function sanitizeSession(raw: unknown, now: number): BrainstormSession | null {
  if (!isPlainRecord(raw)) return null;
  const id = safeString(raw.id, "", 120).trim();
  const title = safeString(raw.title, "", 120).trim();
  if (!id || !title) return null;

  const rawCards = Array.isArray(raw.cards) ? raw.cards : [];
  const seenCardIds = new Set<string>();
  const cards: IdeaCard[] = [];
  for (const item of rawCards.slice(0, 600)) {
    const clean = sanitizeCard(item, now);
    if (clean && !seenCardIds.has(clean.id)) {
      seenCardIds.add(clean.id);
      cards.push(clean);
    }
  }

  // Ensure no dangling parentId references break tree rendering
  const normalizedCards = cards.map((card) =>
    card.parentId && !seenCardIds.has(card.parentId)
      ? { ...card, parentId: null, depth: 0 }
      : card
  );

  const rawGraveyard = Array.isArray(raw.graveyard) ? raw.graveyard : [];
  const seenGraveIds = new Set<string>();
  const graveyard: GraveyardEntry[] = [];
  for (const item of rawGraveyard.slice(0, 200)) {
    const clean = sanitizeGraveyardEntry(item, now);
    if (clean && !seenGraveIds.has(clean.id)) {
      seenGraveIds.add(clean.id);
      graveyard.push(clean);
    }
  }

  return {
    id,
    title,
    seedPrompt: safeString(raw.seedPrompt, "", 4000),
    sessionConstraints: safeString(raw.sessionConstraints, "", 2000),
    updatedAt: safeTimestamp(raw.updatedAt, now),
    cards: normalizedCards,
    graveyard,
    brief: sanitizeBrief(raw.brief, now),
  };
}

function sanitizeCustomSkill(raw: unknown): CreativeSkill | null {
  if (!isPlainRecord(raw)) return null;
  const id = safeString(raw.id, "", 120).trim();
  const name = safeString(raw.name, "", 100).trim();
  const badge = safeString(raw.badge, "", 32).trim().toUpperCase();
  const systemInstruction = safeString(raw.systemInstruction, "", 4000).trim();
  if (!id || !name || !badge || !systemInstruction) return null;

  return {
    id,
    name,
    badge,
    subtitle:
      safeString(raw.subtitle, "", 140).trim() ||
      (systemInstruction.length > 70
        ? `${systemInstruction.slice(0, 67)}...`
        : systemInstruction),
    systemInstruction,
    accentColor: safeHexColor(raw.accentColor, "#39FF88"),
    outputCount: clampInt(raw.outputCount, 1, 6, 3),
    // Never allow imported skills to impersonate built-in skills
    builtIn: false,
  };
}

function sanitizeOptionalTuning(raw: unknown): Partial<DeckTuningConfig> | undefined {
  if (!isPlainRecord(raw)) return undefined;
  const out: Partial<DeckTuningConfig> = {};
  if (raw.reasoningPreset === "fast" || raw.reasoningPreset === "balanced" || raw.reasoningPreset === "deep") {
    out.reasoningPreset = raw.reasoningPreset as ReasoningPreset;
  }
  if (raw.divergence === "grounded" || raw.divergence === "balanced" || raw.divergence === "wild") {
    out.divergence = raw.divergence as DivergenceLevel;
  }
  if (typeof raw.globalContext === "string") {
    out.globalContext = safeString(raw.globalContext, "", 2000);
  }
  return Object.keys(out).length > 0 ? out : undefined;
}

function sanitizeOptionalUiPrefs(raw: unknown): Partial<UiPreferences> | undefined {
  if (!isPlainRecord(raw)) return undefined;
  const out: Partial<UiPreferences> = {};
  if (raw.theme === "dark" || raw.theme === "light") out.theme = raw.theme;
  if (typeof raw.showGrid === "boolean") out.showGrid = raw.showGrid;
  if (typeof raw.compactCards === "boolean") out.compactCards = raw.compactCards;
  return Object.keys(out).length > 0 ? out : undefined;
}

/**
 * Validates and sanitizes raw JSON text exported from NEURAL//DECK.
 * Never reads or returns API keys. Throws an Error with a clear message on invalid data.
 */
export function validateAndParseBackup(rawText: string): ParsedBackupPayload {
  if (typeof rawText !== "string" || !rawText.trim()) {
    throw new Error("Backup file is empty.");
  }
  if (new Blob([rawText]).size > MAX_BACKUP_BYTES) {
    throw new Error("Backup file exceeds the 5 MB safety limit.");
  }

  let parsed: unknown;
  try {
    parsed = JSON.parse(rawText);
  } catch {
    throw new Error("File is not valid JSON.");
  }

  if (!isPlainRecord(parsed)) {
    throw new Error("Backup must be a JSON object exported by NEURAL//DECK.");
  }

  const now = Date.now();
  const rawSessions = Array.isArray(parsed.sessions) ? parsed.sessions : [];
  const seenSessionIds = new Set<string>();
  const sessions: BrainstormSession[] = [];
  for (const item of rawSessions.slice(0, 100)) {
    const clean = sanitizeSession(item, now);
    if (clean && !seenSessionIds.has(clean.id)) {
      seenSessionIds.add(clean.id);
      sessions.push(clean);
    }
  }

  const rawSkills = Array.isArray(parsed.customSkills) ? parsed.customSkills : [];
  const seenSkillIds = new Set<string>();
  const customSkills: CreativeSkill[] = [];
  for (const item of rawSkills.slice(0, 100)) {
    const clean = sanitizeCustomSkill(item);
    if (clean && !seenSkillIds.has(clean.id)) {
      seenSkillIds.add(clean.id);
      customSkills.push(clean);
    }
  }

  if (sessions.length === 0 && customSkills.length === 0) {
    throw new Error(
      "No valid NEURAL//DECK sessions or custom skills found in this file."
    );
  }

  const exportedAt =
    typeof parsed.exportedAt === "string" && parsed.exportedAt.trim()
      ? parsed.exportedAt.trim().slice(0, 64)
      : null;

  return {
    exportedAt,
    sessions,
    customSkills,
    tuning: sanitizeOptionalTuning(parsed.tuning),
    uiPrefs: sanitizeOptionalUiPrefs(parsed.uiPrefs),
  };
}

export function summarizeBackup(payload: ParsedBackupPayload): BackupSummary {
  const cardCount = payload.sessions.reduce((sum, s) => sum + s.cards.length, 0);
  return {
    sessionCount: payload.sessions.length,
    cardCount,
    customSkillCount: payload.customSkills.length,
    exportedAt: payload.exportedAt,
  };
}

/**
 * Combines incoming backup data with current local sessions & custom skills.
 * - "merge": keeps all existing sessions; updates colliding IDs only if incoming is newer; prepends new sessions.
 * - "replace": replaces sessions (when incoming has sessions) and custom skills completely.
 */
export function mergeBackupData(
  currentSessions: BrainstormSession[],
  currentCustomSkills: CreativeSkill[],
  incoming: ParsedBackupPayload,
  mode: BackupImportMode
): BackupMergeResult {
  if (mode === "replace") {
    const nextSessions =
      incoming.sessions.length > 0 ? incoming.sessions : currentSessions;
    const nextSkills = incoming.customSkills;
    return {
      sessions: nextSessions,
      customSkills: nextSkills,
      stats: {
        addedSessions: incoming.sessions.length,
        updatedSessions: 0,
        addedSkills: incoming.customSkills.length,
        totalSessions: nextSessions.length,
      },
    };
  }

  // Safe Merge mode
  const byId = new Map<string, BrainstormSession>();
  for (const session of currentSessions) {
    byId.set(session.id, session);
  }

  let addedSessions = 0;
  let updatedSessions = 0;
  const brandNewSessions: BrainstormSession[] = [];

  for (const inc of incoming.sessions) {
    const existing = byId.get(inc.id);
    if (!existing) {
      brandNewSessions.push(inc);
      byId.set(inc.id, inc);
      addedSessions += 1;
    } else if (inc.updatedAt > existing.updatedAt) {
      byId.set(inc.id, inc);
      updatedSessions += 1;
    }
  }

  const mergedSessions = [
    ...brandNewSessions,
    ...currentSessions.map((s) => byId.get(s.id) ?? s),
  ];

  const skillById = new Map<string, CreativeSkill>();
  for (const skill of currentCustomSkills) {
    skillById.set(skill.id, skill);
  }
  let addedSkills = 0;
  for (const incSkill of incoming.customSkills) {
    if (!skillById.has(incSkill.id)) addedSkills += 1;
    skillById.set(incSkill.id, incSkill);
  }

  return {
    sessions: mergedSessions,
    customSkills: Array.from(skillById.values()),
    stats: {
      addedSessions,
      updatedSessions,
      addedSkills,
      totalSessions: mergedSessions.length,
    },
  };
}

/**
 * Reconciles tuning & UI preferences on backup import.
 * - "merge": preserves local tuning and UI preferences unchanged.
 * - "replace": overlays sanitized incoming tuning/uiPrefs onto current local
 *   settings and maps any retired OpenRouter model to DEFAULT_OPENROUTER_MODEL.
 */
export function resolveImportedPreferences(
  currentTuning: DeckTuningConfig,
  currentUiPrefs: UiPreferences,
  incoming: ParsedBackupPayload,
  mode: BackupImportMode
): { tuning: DeckTuningConfig; uiPrefs: UiPreferences } {
  if (mode === "merge") {
    return { tuning: currentTuning, uiPrefs: currentUiPrefs };
  }

  const mergedTuning: DeckTuningConfig = {
    ...currentTuning,
    ...incoming.tuning,
  };
  const rawModel =
    typeof mergedTuning.openRouterModel === "string"
      ? mergedTuning.openRouterModel.trim()
      : "";
  if (!rawModel || RETIRED_OPENROUTER_MODELS.has(rawModel)) {
    mergedTuning.openRouterModel = DEFAULT_OPENROUTER_MODEL;
  } else {
    mergedTuning.openRouterModel = rawModel;
  }

  return {
    tuning: mergedTuning,
    uiPrefs: {
      ...currentUiPrefs,
      ...incoming.uiPrefs,
    },
  };
}
