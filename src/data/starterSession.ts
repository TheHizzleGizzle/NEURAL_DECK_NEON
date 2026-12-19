import type { BrainstormSession } from "../types/deck";

export function generateId(): string {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  return `id-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

const LEGACY_DEMO_TITLE = "AMBIENT_FOCUS_OS";
const LEGACY_DEMO_SEED =
  "Design a mobile tool that helps deep thinkers enter flow state without gamified streak guilt.";
const LEGACY_DEMO_CONSTRAINTS =
  "Solo indie build, privacy-first local storage, delivers value in under 15 seconds without onboarding.";
const LEGACY_DEMO_CARD_TITLES = [
  "Acoustic Bio-Rhythm Cockpit",
  "Zero-UI Lockscreen Cartridge",
  "Multiplayer Ghost Co-Working",
  "Context-Snapshot Parking Lot",
];
const LEGACY_DEMO_GRAVE_TITLE = "Daily Flame Streak Leaderboard";

export function isLegacyDemoSessionList(sessions: BrainstormSession[]): boolean {
  if (sessions.length !== 1) return false;
  const s = sessions[0];
  if (!s || typeof s !== "object") return false;
  if (s.title !== LEGACY_DEMO_TITLE) return false;
  if (s.seedPrompt !== LEGACY_DEMO_SEED) return false;
  if ((s.sessionConstraints ?? "") !== LEGACY_DEMO_CONSTRAINTS) return false;
  if (s.brief) return false;
  if (!Array.isArray(s.cards) || s.cards.length !== LEGACY_DEMO_CARD_TITLES.length) {
    return false;
  }
  if (
    !LEGACY_DEMO_CARD_TITLES.every(
      (title, index) => s.cards[index]?.title === title
    )
  ) {
    return false;
  }
  if (!Array.isArray(s.graveyard) || s.graveyard.length !== 1) return false;
  return s.graveyard[0]?.archivedCard?.title === LEGACY_DEMO_GRAVE_TITLE;
}

export function createStarterSession(): BrainstormSession {
  return {
    id: generateId(),
    title: "SESSION_01",
    seedPrompt: "",
    sessionConstraints: "",
    updatedAt: Date.now(),
    cards: [],
    graveyard: [],
    brief: null,
  };
}
