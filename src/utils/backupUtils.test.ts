import test from "node:test";
import assert from "node:assert/strict";
import {
  mergeBackupData,
  resolveImportedPreferences,
  summarizeBackup,
  validateAndParseBackup,
} from "./backupUtils";
import { KONAMI_SEQUENCE, advanceKonamiBuffer } from "./overclock";
import type {
  BrainstormSession,
  CreativeSkill,
  DeckTuningConfig,
  UiPreferences,
} from "../types/deck";

function makeSession(overrides: Partial<BrainstormSession> = {}): BrainstormSession {
  return {
    id: "sess_1",
    title: "ALPHA_DECK",
    seedPrompt: "Build a synth",
    sessionConstraints: "",
    updatedAt: 1000,
    cards: [
      {
        id: "card_1",
        parentId: null,
        depth: 0,
        title: "Pocket Sequencer",
        summary: "Compact step sequencer",
        rationale: "Fits in a jacket pocket",
        skillBadge: "10X_DIVERGE",
        accentColor: "#00F0FF",
        tags: ["hardware"],
        starred: false,
        collapsed: false,
        createdAt: 1000,
        author: "ai",
      },
    ],
    graveyard: [],
    brief: null,
    ...overrides,
  };
}

function makeSkill(overrides: Partial<CreativeSkill> = {}): CreativeSkill {
  return {
    id: "custom_1",
    name: "Retro Critic",
    badge: "RETRO",
    subtitle: "80s hardware lens",
    systemInstruction: "Judge through 1986 industrial design.",
    accentColor: "#39FF88",
    outputCount: 3,
    builtIn: false,
    ...overrides,
  };
}

test("validateAndParseBackup parses valid backup, sanitizes colors/ratings, and forces custom skills builtIn=false", () => {
  const raw = JSON.stringify({
    exportedAt: "2026-12-12T00:00:00.000Z",
    providerKeys: { geminiApiKey: "SHOULD_NEVER_BE_READ" },
    sessions: [
      {
        id: "sess_a",
        title: "MY_SESSION",
        seedPrompt: "Test seed",
        updatedAt: 2000,
        cards: [
          {
            id: "c1",
            parentId: "missing_parent",
            depth: 3,
            title: "Orphan Card",
            summary: "Should normalize to root",
            accentColor: "javascript:alert(1)",
            ratings: { impact: 99, effort: 2 },
            tags: ["#Hardware", "Audio Gear"],
          },
        ],
        graveyard: [],
      },
    ],
    customSkills: [
      {
        id: "custom_x",
        name: "Wild Card",
        badge: "wild_card",
        systemInstruction: "Think wildly.",
        accentColor: "not-a-hex",
        outputCount: 50,
        builtIn: true,
      },
    ],
  });

  const parsed = validateAndParseBackup(raw);
  const summary = summarizeBackup(parsed);
  assert.equal(summary.sessionCount, 1);
  assert.equal(summary.cardCount, 1);
  assert.equal(summary.customSkillCount, 1);

  const card = parsed.sessions[0].cards[0];
  assert.equal(card.parentId, null);
  assert.equal(card.depth, 0);
  assert.equal(card.accentColor, "#00F0FF");
  assert.deepEqual(card.ratings, { impact: 5, effort: 2 });
  assert.deepEqual(card.tags, ["hardware", "audio-gear"]);

  const skill = parsed.customSkills[0];
  assert.equal(skill.builtIn, false);
  assert.equal(skill.badge, "WILD_CARD");
  assert.equal(skill.accentColor, "#39FF88");
  assert.equal(skill.outputCount, 6);
  assert.equal("providerKeys" in (parsed as unknown as Record<string, unknown>), false);
});

test("validateAndParseBackup rejects empty, invalid JSON, and unrelated JSON objects", () => {
  assert.throws(() => validateAndParseBackup(""), /empty/i);
  assert.throws(() => validateAndParseBackup("{broken"), /valid JSON/i);
  assert.throws(() => validateAndParseBackup("[]"), /JSON object/i);
  assert.throws(
    () => validateAndParseBackup(JSON.stringify({ hello: "world" })),
    /No valid NEURAL\/\/DECK/i
  );
});

test("mergeBackupData safe-merges sessions by keeping newer updatedAt and preserving local sessions", () => {
  const localOlder = makeSession({ id: "sess_shared", title: "OLD_LOCAL", updatedAt: 1000 });
  const localOnly = makeSession({ id: "sess_local_only", title: "LOCAL_ONLY", updatedAt: 1500 });
  const localNewer = makeSession({ id: "sess_local_newer", title: "KEEP_LOCAL", updatedAt: 5000 });

  const incoming = validateAndParseBackup(
    JSON.stringify({
      sessions: [
        makeSession({ id: "sess_shared", title: "NEWER_IMPORT", updatedAt: 3000 }),
        makeSession({ id: "sess_local_newer", title: "STALE_IMPORT", updatedAt: 2000 }),
        makeSession({ id: "sess_brand_new", title: "BRAND_NEW", updatedAt: 4000 }),
      ],
      customSkills: [makeSkill({ id: "custom_2", badge: "NEW_SKILL" })],
    })
  );

  const merged = mergeBackupData(
    [localOlder, localOnly, localNewer],
    [makeSkill({ id: "custom_1" })],
    incoming,
    "merge"
  );

  assert.equal(merged.stats.addedSessions, 1);
  assert.equal(merged.stats.updatedSessions, 1);
  assert.equal(merged.stats.addedSkills, 1);
  assert.equal(merged.sessions.length, 4);
  assert.equal(merged.sessions[0].id, "sess_brand_new");
  assert.equal(
    merged.sessions.find((s) => s.id === "sess_shared")?.title,
    "NEWER_IMPORT"
  );
  assert.equal(
    merged.sessions.find((s) => s.id === "sess_local_newer")?.title,
    "KEEP_LOCAL"
  );
  assert.ok(merged.sessions.some((s) => s.id === "sess_local_only"));
  assert.equal(merged.customSkills.length, 2);
});

test("mergeBackupData replace mode swaps sessions and custom skills cleanly", () => {
  const incoming = validateAndParseBackup(
    JSON.stringify({
      sessions: [makeSession({ id: "sess_only", title: "REPLACED" })],
      customSkills: [],
    })
  );
  const res = mergeBackupData(
    [makeSession({ id: "sess_old" })],
    [makeSkill({ id: "custom_old" })],
    incoming,
    "replace"
  );
  assert.equal(res.sessions.length, 1);
  assert.equal(res.sessions[0].id, "sess_only");
  assert.equal(res.customSkills.length, 0);
});

test("advanceKonamiBuffer detects the Konami sequence case-insensitively and resets after match", () => {
  let buf: string[] = [];
  let matched = false;
  for (const key of ["x", "ArrowUp", ...KONAMI_SEQUENCE.slice(0, -1), "A"]) {
    const res = advanceKonamiBuffer(buf, key);
    buf = res.nextBuffer;
    matched = res.matched;
  }
  assert.equal(matched, true);
  assert.equal(buf.length, 0);
});

test("resolveImportedPreferences preserves local prefs on merge and restores sanitized tuning/uiPrefs on replace", () => {
  const currentTuning: DeckTuningConfig = {
    provider: "gemini",
    openRouterModel: "openrouter/free",
    reasoningPreset: "balanced",
    divergence: "balanced",
    globalContext: "Local persona",
  };
  const currentPrefs: UiPreferences = {
    theme: "dark",
    showGrid: true,
    compactCards: false,
  };
  const incoming = validateAndParseBackup(
    JSON.stringify({
      sessions: [makeSession({ id: "s_imp" })],
      customSkills: [],
      tuning: {
        reasoningPreset: "deep",
        divergence: "wild",
        globalContext: "Imported persona",
      },
      uiPrefs: { theme: "light", showGrid: false, compactCards: true },
    })
  );

  const merged = resolveImportedPreferences(
    currentTuning,
    currentPrefs,
    incoming,
    "merge"
  );
  assert.deepEqual(merged.tuning, currentTuning);
  assert.deepEqual(merged.uiPrefs, currentPrefs);

  const replaced = resolveImportedPreferences(
    currentTuning,
    currentPrefs,
    incoming,
    "replace"
  );
  assert.equal(replaced.tuning.provider, "gemini");
  assert.equal(replaced.tuning.reasoningPreset, "deep");
  assert.equal(replaced.tuning.divergence, "wild");
  assert.equal(replaced.tuning.globalContext, "Imported persona");
  assert.deepEqual(replaced.uiPrefs, {
    theme: "light",
    showGrid: false,
    compactCards: true,
  });
});

test("resolveImportedPreferences maps retired openRouterModel to openrouter/free on replace", () => {
  const currentTuning: DeckTuningConfig = {
    provider: "openrouter",
    openRouterModel: "anthropic/claude-sonnet-4",
    reasoningPreset: "balanced",
    divergence: "balanced",
    globalContext: "Local persona",
  };
  const currentPrefs: UiPreferences = {
    theme: "dark",
    showGrid: true,
    compactCards: false,
  };

  // Pre-update backup carrying retired google/gemini-2.5-flash in incoming.tuning
  const incomingWithRetired = {
    exportedAt: "2026-12-01T00:00:00.000Z",
    sessions: [makeSession({ id: "s_legacy" })],
    customSkills: [],
    tuning: {
      openRouterModel: "google/gemini-2.5-flash",
      reasoningPreset: "deep" as const,
    },
  };

  const merged = resolveImportedPreferences(
    currentTuning,
    currentPrefs,
    incomingWithRetired,
    "merge"
  );
  assert.equal(merged.tuning.openRouterModel, "anthropic/claude-sonnet-4");

  const replaced = resolveImportedPreferences(
    currentTuning,
    currentPrefs,
    incomingWithRetired,
    "replace"
  );
  assert.equal(replaced.tuning.openRouterModel, "openrouter/free");
  assert.equal(replaced.tuning.reasoningPreset, "deep");

  // Also upgrades if local currentTuning carried a retired model during replace
  const legacyLocalTuning: DeckTuningConfig = {
    ...currentTuning,
    openRouterModel: "google/gemini-2.5-flash",
  };
  const parsedBackup = validateAndParseBackup(
    JSON.stringify({
      sessions: [makeSession({ id: "s_legacy_2" })],
      customSkills: [],
      tuning: {
        openRouterModel: "google/gemini-2.5-flash",
        reasoningPreset: "fast",
      },
    })
  );
  const replacedFromLegacyLocal = resolveImportedPreferences(
    legacyLocalTuning,
    currentPrefs,
    parsedBackup,
    "replace"
  );
  assert.equal(replacedFromLegacyLocal.tuning.openRouterModel, "openrouter/free");
  assert.equal(replacedFromLegacyLocal.tuning.reasoningPreset, "fast");
});
