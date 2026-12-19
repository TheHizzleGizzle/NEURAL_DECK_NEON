import test from "node:test";
import assert from "node:assert/strict";
import {
  ACTIVE_SESSION_KEY,
  CORRUPT_SESSIONS_BACKUP_KEY,
  CUSTOM_SKILLS_KEY,
  PROVIDER_KEYS_KEY,
  SESSIONS_KEY,
  TUNING_KEY,
  UI_PREFS_KEY,
  getDefaultTuning,
  loadProviderKeys,
  loadSessions,
  loadTuningConfig,
  saveProviderKeys,
  estimateLocalStorageBytes,
} from "./storage";
import { reconcileStorageEvent } from "./tabSync";
import { detectInAppBrowser, isMobileChromium, isStandaloneDisplayMode } from "./browserEnv";
import { buildDiagnosticsReport, redactSecrets } from "./diagnostics";
import type { BrainstormSession } from "../types/deck";

function installMockStorage(options?: { failOnSet?: boolean }) {
  const store = new Map<string, string>();
  const mock = {
    get length() {
      return store.size;
    },
    clear: () => store.clear(),
    getItem: (k: string) => store.get(k) ?? null,
    key: (i: number) => Array.from(store.keys())[i] ?? null,
    removeItem: (k: string) => {
      store.delete(k);
    },
    setItem: (k: string, v: string) => {
      if (options?.failOnSet) throw new DOMException("QuotaExceededError", "QuotaExceededError");
      store.set(k, v);
    },
  } as Storage;
  const prevDescriptor = Object.getOwnPropertyDescriptor(globalThis, "localStorage");
  Object.defineProperty(globalThis, "localStorage", {
    value: mock,
    configurable: true,
    writable: true,
  });
  return {
    store,
    restore: () => {
      if (prevDescriptor) {
        Object.defineProperty(globalThis, "localStorage", prevDescriptor);
      } else {
        delete (globalThis as { localStorage?: Storage }).localStorage;
      }
    },
  };
}

function makeSession(id: string, title: string, updatedAt: number): BrainstormSession {
  return { id, title, seedPrompt: "Seed", updatedAt, cards: [], graveyard: [] };
}

test("saveProviderKeys trims whitespace and returns false on QuotaExceededError", (t) => {
  const okStorage = installMockStorage();
  t.after(okStorage.restore);

  assert.equal(
    saveProviderKeys({ geminiApiKey: "  AIzaTestKey123456\n", openRouterApiKey: " sk-or-v1-abc " }),
    true
  );
  assert.deepEqual(loadProviderKeys(), {
    geminiApiKey: "AIzaTestKey123456",
    openRouterApiKey: "sk-or-v1-abc",
  });

  okStorage.restore();
  const fullStorage = installMockStorage({ failOnSet: true });
  t.after(fullStorage.restore);
  assert.equal(
    saveProviderKeys({ geminiApiKey: "AIzaTestKey123456", openRouterApiKey: "" }),
    false
  );
});

test("getDefaultTuning defaults to openrouter/free and loadTuningConfig migrates retired google/gemini-2.5-flash", (t) => {
  const mock = installMockStorage();
  t.after(mock.restore);

  assert.equal(getDefaultTuning().openRouterModel, "openrouter/free");

  mock.store.set(
    TUNING_KEY,
    JSON.stringify({ provider: "openrouter", openRouterModel: "google/gemini-2.5-flash" })
  );
  assert.equal(loadTuningConfig().openRouterModel, "openrouter/free");
});

test("reconcileStorageEvent merges newer sibling-tab sessions and safely ignores null or corrupt JSON", () => {
  const current = [
    makeSession("s1", "LOCAL_OLDER", 1000),
    makeSession("s2", "LOCAL_NEWER", 5000),
  ];

  // Corrupt or cleared payloads never crash or wipe sessions
  assert.equal(reconcileStorageEvent(SESSIONS_KEY, null, current, []), null);
  assert.equal(reconcileStorageEvent(SESSIONS_KEY, "{broken", current, []), null);
  assert.equal(reconcileStorageEvent(PROVIDER_KEYS_KEY, "{broken", current, []), null);
  assert.equal(reconcileStorageEvent(PROVIDER_KEYS_KEY, "{}", current, []), null);
  assert.equal(reconcileStorageEvent(PROVIDER_KEYS_KEY, '{"corrupt":1}', current, []), null);
  assert.equal(reconcileStorageEvent(PROVIDER_KEYS_KEY, '{"geminiApiKey":123}', current, []), null);
  assert.equal(
    reconcileStorageEvent(PROVIDER_KEYS_KEY, '{"geminiApiKey":"AIzaValid1234","openRouterApiKey":null}', current, []),
    null
  );
  assert.equal(reconcileStorageEvent(TUNING_KEY, null, current, []), null);
  assert.equal(reconcileStorageEvent(TUNING_KEY, "{broken", current, []), null);
  assert.equal(reconcileStorageEvent(UI_PREFS_KEY, null, current, []), null);
  assert.equal(reconcileStorageEvent(UI_PREFS_KEY, "true", current, []), null); // non-object

  // Valid incoming sessions merge by updatedAt
  const incoming = [
    makeSession("s1", "REMOTE_NEWER", 3000),
    makeSession("s2", "REMOTE_STALE", 2000),
    makeSession("s3", "REMOTE_ADDED", 4000),
  ];
  const patch = reconcileStorageEvent(SESSIONS_KEY, JSON.stringify(incoming), current, []);
  assert.ok(patch?.sessions);
  assert.equal(patch.sessions.find((s) => s.id === "s1")?.title, "REMOTE_NEWER");
  assert.equal(patch.sessions.find((s) => s.id === "s2")?.title, "LOCAL_NEWER");
  assert.equal(patch.sessions.some((s) => s.id === "s3"), true);

  // Clearing provider keys or deleting the last custom skill in another tab reflects cleared state
  const keyPatch = reconcileStorageEvent(
    PROVIDER_KEYS_KEY,
    JSON.stringify({ geminiApiKey: "", openRouterApiKey: "" }),
    current,
    []
  );
  assert.deepEqual(keyPatch?.providerKeys, { geminiApiKey: "", openRouterApiKey: "" });

  const emptySkillPatch = reconcileStorageEvent(CUSTOM_SKILLS_KEY, "[]", current, []);
  assert.deepEqual(emptySkillPatch?.customSkills, []);

  // Tuning sync migrates retired model
  const tuningPatch = reconcileStorageEvent(
    TUNING_KEY,
    JSON.stringify({ provider: "openrouter", openRouterModel: "google/gemini-2.5-flash" }),
    current,
    []
  );
  assert.equal(tuningPatch?.tuning?.openRouterModel, "openrouter/free");

  // UI prefs sync
  const uiPatch = reconcileStorageEvent(
    UI_PREFS_KEY,
    JSON.stringify({ theme: "light", showGrid: false }),
    current,
    []
  );
  assert.deepEqual(uiPatch?.uiPrefs, { theme: "light", showGrid: false, compactCards: false });
});

test("detectInAppBrowser flags Discord/WhatsApp/WebView and ignores standard Chrome", () => {
  assert.equal(
    detectInAppBrowser("Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Discord/260.0"),
    "Discord"
  );
  assert.equal(
    detectInAppBrowser("Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 WhatsApp/2.25"),
    "WhatsApp"
  );
  assert.equal(
    detectInAppBrowser("Mozilla/5.0 (Linux; Android 15; Pixel 9; wv) AppleWebKit/537.36 Chrome/135.0 Mobile Safari/537.36"),
    "an in-app browser"
  );
  assert.equal(
    detectInAppBrowser("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 Instagram 300.0"),
    "Instagram"
  );
  assert.equal(
    detectInAppBrowser("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 FBAN/FB4A;FBAV/450.0"),
    "Facebook"
  );
  assert.equal(
    detectInAppBrowser("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148 [FBAN/MessengerForiOS;FBAV/450.0]"),
    "Messenger"
  );
  assert.equal(
    detectInAppBrowser("Mozilla/5.0 (Linux; Android 15; Pixel 9 Build/WV.1234) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Mobile Safari/537.36"),
    null
  );
  assert.equal(
    detectInAppBrowser("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) Line/14.0.0"),
    "Line"
  );
  assert.equal(
    detectInAppBrowser("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) Snapchat/12.0"),
    "Snapchat"
  );
  assert.equal(
    detectInAppBrowser("Mozilla/5.0 (Linux; Android 14; BytedanceWebview) Chrome/130.0"),
    "TikTok"
  );

  const mobileChrome =
    "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Mobile Safari/537.36";
  assert.equal(detectInAppBrowser(mobileChrome), null);
  assert.equal(isMobileChromium(mobileChrome), true);
  assert.equal(
    isMobileChromium("Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/135.0.0.0 Safari/537.36"),
    false
  );
});

test("isStandaloneDisplayMode returns false safely when window is missing and true when standalone matchMedia matches", (t) => {
  assert.equal(isStandaloneDisplayMode(), false);

  const prevWindow = Object.getOwnPropertyDescriptor(globalThis, "window");
  t.after(() => {
    if (prevWindow) {
      Object.defineProperty(globalThis, "window", prevWindow);
    } else {
      delete (globalThis as { window?: unknown }).window;
    }
  });

  Object.defineProperty(globalThis, "window", {
    value: {
      matchMedia: (query: string) => ({
        matches: query === "(display-mode: standalone)",
      }),
    },
    configurable: true,
    writable: true,
  });
  assert.equal(isStandaloneDisplayMode(), true);
});

test("estimateLocalStorageBytes ignores non-neural and PROVIDER_KEYS_KEY", (t) => {
  const mock = installMockStorage();
  t.after(mock.restore);

  mock.store.set(PROVIDER_KEYS_KEY, JSON.stringify({ geminiApiKey: "SECRET_KEY_12345", openRouterApiKey: "" }));
  mock.store.set("other_unrelated_key", "1234567890");
  mock.store.set(SESSIONS_KEY, "[]");

  // Only SESSIONS_KEY is counted: (key.length + value.length) * 2
  const expectedBytes = (SESSIONS_KEY.length + "[]".length) * 2;
  assert.equal(estimateLocalStorageBytes(), expectedBytes);
});

test("buildDiagnosticsReport redacts echoed keys and emits only boolean key presence", () => {
  assert.equal(
    redactSecrets("Failed with AIzaSyAbCdEf123456 and sk-or-v1-abcdef123456 and Bearer tok_12345"),
    "Failed with [REDACTED] and [REDACTED] and Bearer [REDACTED]"
  );

  const report = buildDiagnosticsReport({
    appVersion: "1.0.0",
    buildSha: "abc1234",
    isNative: false,
    isStandalone: true,
    inAppBrowser: null,
    isOnline: true,
    provider: "gemini",
    activeModel: "sk-or-v1-leakedmodelkey99",
    hasGeminiKey: true,
    hasOpenRouterKey: false,
    sessionCount: 2,
    storageApproxKb: 14,
    storageFull: false,
    lastError: "HTTP 401 for key AIzaSySecretLeak99999",
  });

  assert.match(report, /version: 1\.0\.0 \(abc1234\)/);
  assert.match(report, /platform: web-pwa-standalone/);
  assert.match(report, /activeModel: \[REDACTED\]/);
  assert.match(report, /geminiKeySaved: true/);
  assert.match(report, /openRouterKeySaved: false/);
  assert.doesNotMatch(report, /AIzaSySecretLeak/);
  assert.doesNotMatch(report, /sk-or-v1-leakedmodelkey99/);
  assert.match(report, /\[REDACTED\]/);
});

function makeLegacyDemoSession(): BrainstormSession {
  return {
    id: "legacy-demo-id",
    title: "AMBIENT_FOCUS_OS",
    seedPrompt:
      "Design a mobile tool that helps deep thinkers enter flow state without gamified streak guilt.",
    sessionConstraints:
      "Solo indie build, privacy-first local storage, delivers value in under 15 seconds without onboarding.",
    updatedAt: 1000,
    brief: null,
    cards: [
      { id: "c1", parentId: null, depth: 0, title: "Acoustic Bio-Rhythm Cockpit", summary: "s", rationale: "r", skillBadge: "SEED", accentColor: "#00F0FF", tags: [], starred: true, collapsed: false, createdAt: 1000 },
      { id: "c2", parentId: "c1", depth: 1, title: "Zero-UI Lockscreen Cartridge", summary: "s", rationale: "r", skillBadge: "SCAMPER", accentColor: "#FF2E93", tags: [], starred: true, collapsed: false, createdAt: 1000 },
      { id: "c3", parentId: "c1", depth: 1, title: "Multiplayer Ghost Co-Working", summary: "s", rationale: "r", skillBadge: "ANALOGY", accentColor: "#A855F7", tags: [], starred: false, collapsed: false, createdAt: 1000 },
      { id: "c4", parentId: null, depth: 0, title: "Context-Snapshot Parking Lot", summary: "s", rationale: "r", skillBadge: "1ST_PRINC", accentColor: "#39FF88", tags: [], starred: false, collapsed: false, createdAt: 1000 },
    ],
    graveyard: [
      {
        id: "g1",
        reasonTag: "TOO_CLICHE",
        antiPatternRule: "No streaks",
        activeInPrompts: true,
        banishedAt: 1000,
        archivedCard: { id: "r1", parentId: null, depth: 0, title: "Daily Flame Streak Leaderboard", summary: "s", rationale: "r", skillBadge: "SEED", accentColor: "#FF3864", tags: [], starred: false, collapsed: false, createdAt: 1000 },
      },
    ],
  };
}

test("loadSessions returns a blank unused SESSION_01 on empty storage", (t) => {
  const mock = installMockStorage();
  t.after(mock.restore);

  const sessions = loadSessions();
  assert.equal(sessions.length, 1);
  assert.equal(sessions[0].title, "SESSION_01");
  assert.equal(sessions[0].seedPrompt, "");
  assert.equal(sessions[0].sessionConstraints, "");
  assert.deepEqual(sessions[0].cards, []);
  assert.deepEqual(sessions[0].graveyard, []);
  assert.equal(sessions[0].brief, null);
  assert.equal(mock.store.get(ACTIVE_SESSION_KEY), sessions[0].id);
});

test("loadSessions replaces untouched legacy AMBIENT_FOCUS_OS demo session without corrupt backup", (t) => {
  const mock = installMockStorage();
  t.after(mock.restore);

  mock.store.set(SESSIONS_KEY, JSON.stringify([makeLegacyDemoSession()]));
  mock.store.set(ACTIVE_SESSION_KEY, "legacy-demo-id");

  const sessions = loadSessions();
  assert.equal(sessions.length, 1);
  assert.equal(sessions[0].title, "SESSION_01");
  assert.equal(sessions[0].seedPrompt, "");
  assert.deepEqual(sessions[0].cards, []);
  assert.deepEqual(sessions[0].graveyard, []);
  assert.equal(mock.store.get(ACTIVE_SESSION_KEY), sessions[0].id);
  assert.equal(mock.store.has(CORRUPT_SESSIONS_BACKUP_KEY), false);

  const persisted = JSON.parse(mock.store.get(SESSIONS_KEY) ?? "[]") as BrainstormSession[];
  assert.equal(persisted[0]?.title, "SESSION_01");
  assert.equal(persisted[0]?.cards.length, 0);
});

test("loadSessions preserves modified legacy sessions and user-created sessions", (t) => {
  const mock = installMockStorage();
  t.after(mock.restore);

  const modifiedSeed = { ...makeLegacyDemoSession(), seedPrompt: "Custom user seed" };
  mock.store.set(SESSIONS_KEY, JSON.stringify([modifiedSeed]));
  assert.equal(loadSessions()[0].title, "AMBIENT_FOCUS_OS");
  assert.equal(loadSessions()[0].seedPrompt, "Custom user seed");

  const extraCard = makeLegacyDemoSession();
  extraCard.cards.push({
    id: "c5",
    parentId: null,
    depth: 0,
    title: "User Added Card",
    summary: "s",
    rationale: "r",
    skillBadge: "MANUAL",
    accentColor: "#00F0FF",
    tags: [],
    starred: false,
    collapsed: false,
    createdAt: 2000,
  });
  mock.store.set(SESSIONS_KEY, JSON.stringify([extraCard]));
  assert.equal(loadSessions()[0].cards.length, 5);

  mock.store.set(SESSIONS_KEY, JSON.stringify([makeLegacyDemoSession(), makeSession("s2", "USER_DECK", 2000)]));
  assert.equal(loadSessions().length, 2);
});
