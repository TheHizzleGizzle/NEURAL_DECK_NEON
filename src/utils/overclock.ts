import type { CreativeSkill } from "../types/deck";

export const OVERCLOCK_STORAGE_KEY = "neural_deck_overclock_v1";

export const KONAMI_SEQUENCE = [
  "ArrowUp",
  "ArrowUp",
  "ArrowDown",
  "ArrowDown",
  "ArrowLeft",
  "ArrowRight",
  "ArrowLeft",
  "ArrowRight",
  "b",
  "a",
] as const;

/**
 * Secret bonus cartridge unlocked by blowing dust out of the deck
 * (clicking NEURAL//DECK 5x rapidly or entering the Konami code).
 */
export const CHAOS_GREMLIN_SKILL: CreativeSkill = {
  id: "skill_secret_chaos_gremlin",
  name: "Chaos Gremlin",
  badge: "CHAOS_GREMLIN",
  subtitle: "What if the weirdest bug WAS the flagship mechanic?",
  systemInstruction:
    "Act as a mischievously brilliant indie systems designer who believes every great breakthrough started as an accident. Take the idea and flip its biggest flaw, edge case, or user misuse into an intentional, delightfully chaotic flagship feature. Keep every proposal concrete, witty, and genuinely buildable—not random nonsense.",
  accentColor: "#FFB800",
  outputCount: 3,
  builtIn: true,
};

export function loadOverclockUnlocked(): boolean {
  try {
    return localStorage.getItem(OVERCLOCK_STORAGE_KEY) === "1";
  } catch {
    return false;
  }
}

export function saveOverclockUnlocked(active: boolean): void {
  try {
    if (active) {
      localStorage.setItem(OVERCLOCK_STORAGE_KEY, "1");
    } else {
      localStorage.removeItem(OVERCLOCK_STORAGE_KEY);
    }
  } catch {
    // Ignore storage errors
  }
}

/**
 * Pure Konami sequence tracker: returns updated buffer and whether the sequence completed.
 */
export function advanceKonamiBuffer(
  buffer: readonly string[],
  rawKey: string
): { nextBuffer: string[]; matched: boolean } {
  const key = rawKey.length === 1 ? rawKey.toLowerCase() : rawKey;
  const next = [...buffer, key].slice(-KONAMI_SEQUENCE.length);
  const matched =
    next.length === KONAMI_SEQUENCE.length &&
    KONAMI_SEQUENCE.every((expected, idx) => next[idx] === expected);
  return {
    nextBuffer: matched ? [] : next,
    matched,
  };
}

function getAudioContextCtor(): (new () => AudioContext) | null {
  if (typeof window === "undefined") return null;
  const w = window as unknown as {
    AudioContext?: new () => AudioContext;
    webkitAudioContext?: new () => AudioContext;
  };
  return w.AudioContext ?? w.webkitAudioContext ?? null;
}

/**
 * Plays a crisp, low-volume 8-bit chiptune power-up arpeggio via Web Audio API.
 * Fails silently if audio is blocked or unsupported.
 */
export function playOverclockFanfare(): void {
  try {
    const AudioCtx = getAudioContextCtor();
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const notes = [523.25, 659.25, 783.99, 1046.5, 1318.51]; // C5 E5 G5 C6 E6
    const now = ctx.currentTime;

    notes.forEach((freq, i) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = "square";
      osc.frequency.setValueAtTime(freq, now + i * 0.065);

      gain.gain.setValueAtTime(0.0001, now + i * 0.065);
      gain.gain.linearRampToValueAtTime(0.055, now + i * 0.065 + 0.01);
      gain.gain.exponentialRampToValueAtTime(0.0001, now + i * 0.065 + 0.14);

      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now + i * 0.065);
      osc.stop(now + i * 0.065 + 0.15);
    });

    window.setTimeout(() => {
      void ctx.close().catch(() => {});
    }, 650);
  } catch {
    // Audio playback is strictly optional polish
  }
}

/**
 * Plays a gentle 2-note retro power-down blip when cooling down Overclock mode.
 */
export function playCoolDownTone(): void {
  try {
    const AudioCtx = getAudioContextCtor();
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const notes = [659.25, 392.0]; // E5 -> G4
    const now = ctx.currentTime;

    notes.forEach((freq, i) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = "triangle";
      osc.frequency.setValueAtTime(freq, now + i * 0.08);

      gain.gain.setValueAtTime(0.0001, now + i * 0.08);
      gain.gain.linearRampToValueAtTime(0.05, now + i * 0.08 + 0.01);
      gain.gain.exponentialRampToValueAtTime(0.0001, now + i * 0.08 + 0.14);

      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now + i * 0.08);
      osc.stop(now + i * 0.08 + 0.15);
    });

    window.setTimeout(() => {
      void ctx.close().catch(() => {});
    }, 450);
  } catch {
    // Ignore audio errors
  }
}
