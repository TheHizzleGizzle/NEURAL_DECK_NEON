import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import type {
  BrainstormSession,
  BriefFormat,
  CreativeSkill,
  DeckTuningConfig,
  FilterMode,
  GraveyardEntry,
  IdeaCard,
  IdeaRatings,
  OpenRouterModelInfo,
  ProviderKeys,
  RailTab,
  SynthesizedBrief,
  UiPreferences,
} from "./types/deck";
import {
  branchFromCard,
  fetchOpenRouterModels,
  generateSeedIdeas,
  mashupCards,
  sharpenSeedPrompt,
  synthesizeConvergenceBrief,
} from "./ai/aiClient";
import {
  isAuthOrBillingError,
  isRequestCancelledError,
} from "./ai/directProviders";
import {
  formatActiveEngineLabel,
  getGeminiPresetInfo,
} from "./ai/modelConfig";
import { FEATURED_OPENROUTER_MODELS } from "./ai/openRouterCatalog";
import { IS_NATIVE, copyText, saveTextFile } from "./platform/native";
import { BUILT_IN_SKILLS } from "./data/builtInSkills";
import { generateId } from "./data/starterSession";
import {
  estimateLocalStorageBytes,
  getActiveSessionId,
  loadAllSkills,
  loadCustomSkills,
  loadProviderKeys,
  loadSessions,
  loadTuningConfig,
  loadUiPreferences,
  saveCustomSkills,
  saveProviderKeys,
  saveSessions,
  saveTuningConfig,
  saveUiPreferences,
  setActiveSessionId,
} from "./utils/storage";
import {
  detectInAppBrowser,
  isStandaloneDisplayMode,
} from "./utils/browserEnv";
import { buildDiagnosticsReport, redactSecrets } from "./utils/diagnostics";
import { reconcileStorageEvent } from "./utils/tabSync";
import {
  banishCardSubtree,
  buildCardMetaMaps,
  buildVisibleTree,
  findCardById,
  getActiveGraveyardEntries,
  getAncestorPath,
  getExistingChildTitles,
  normalizeTag,
  reviveGraveyardEntry,
  sessionToMarkdown,
} from "./utils/treeUtils";
import {
  PxBoltIcon,
  PxBranchIcon,
  PxChipIcon,
  PxCommandIcon,
  PxExportIcon,
  PxFolderIcon,
  PxMicIcon,
  PxPlusIcon,
  PxSearchIcon,
  PxSkullIcon,
  PxSlidersIcon,
  PxSparkIcon,
  PxSpliceIcon,
  PxTargetIcon,
} from "./components/PixelIcons";
import { IdeaCardRow } from "./components/IdeaCardRow";
import { SkillsSheet } from "./components/SkillsSheet";
import { WorkstationRail } from "./components/WorkstationRail";
import { BottomSheetShell } from "./components/BottomSheetShell";
import { OptionsDialog } from "./components/OptionsDialog";
import { CommandPaletteDialog } from "./components/CommandPaletteDialog";
import { OfflineIndicator } from "./components/OfflineIndicator";
import {
  BanishDialog,
  ErrorDialog,
  ExportMarkdownDialog,
  ForgeSkillDialog,
  ManualCardDialog,
  SessionSwitcherDialog,
  TextPromptDialog,
} from "./components/DeckDialogs";
import {
  type BackupImportMode,
  type ParsedBackupPayload,
  mergeBackupData,
  resolveImportedPreferences,
} from "./utils/backupUtils";
import {
  CHAOS_GREMLIN_SKILL,
  advanceKonamiBuffer,
  loadOverclockUnlocked,
  playCoolDownTone,
  playOverclockFanfare,
  saveOverclockUnlocked,
} from "./utils/overclock";

/** Filesystem-safe export name (session titles are free text and may contain "/" etc.). */
function toSafeFileName(base: string, ext: string): string {
  const cleaned = base
    .toLowerCase()
    .replace(/[^a-z0-9._-]+/g, "_")
    .replace(/^_+|_+$/g, "");
  return `${cleaned || "neural_deck"}.${ext}`;
}

interface ToastState {
  message: string;
  canUndo?: boolean;
  actionLabel?: string;
  onAction?: () => void;
}

type UndoAction =
  | { type: "banish"; sessionId: string; entryId: string }
  | { type: "delete"; sessionId: string; cards: IdeaCard[] }
  | { type: "purge"; sessionId: string; entry: GraveyardEntry };

export default function App() {
  const [sessions, setSessions] = useState<BrainstormSession[]>(() =>
    loadSessions()
  );
  const [activeSessionId, setActiveSessionIdState] = useState<string>(() => {
    const saved = getActiveSessionId();
    const found = sessions.find((s) => s.id === saved);
    return found ? found.id : sessions[0].id;
  });

  const [baseSkills, setBaseSkills] = useState<CreativeSkill[]>(() =>
    loadAllSkills()
  );
  const [overclockActive, setOverclockActive] = useState<boolean>(() =>
    loadOverclockUnlocked()
  );
  const [overclockBurst, setOverclockBurst] = useState(false);
  const allSkills = useMemo(
    () =>
      overclockActive ? [...baseSkills, CHAOS_GREMLIN_SKILL] : baseSkills,
    [baseSkills, overclockActive]
  );
  const [activeSkillId, setActiveSkillId] = useState<string>(
    () => loadAllSkills()[0]?.id ?? "skill_diverge_10x"
  );
  const [tuning, setTuning] = useState<DeckTuningConfig>(() =>
    loadTuningConfig()
  );
  const [uiPrefs, setUiPrefs] = useState<UiPreferences>(() =>
    loadUiPreferences()
  );
  const [storageFull, setStorageFull] = useState(false);

  const [openRouterModels, setOpenRouterModels] = useState<
    OpenRouterModelInfo[]
  >(FEATURED_OPENROUTER_MODELS);
  const [featuredModels, setFeaturedModels] = useState<OpenRouterModelInfo[]>(
    FEATURED_OPENROUTER_MODELS
  );
  const modelsLoadedRef = useRef(false);
  const modelsLoadingRef = useRef(false);

  // User's own provider API keys for direct BYOK calls (persisted locally, never exported).
  const [providerKeys, setProviderKeys] = useState<ProviderKeys>(() =>
    loadProviderKeys()
  );
  const [keySaveFailed, setKeySaveFailed] = useState(false);
  const handleUpdateProviderKeys = (next: ProviderKeys) => {
    setProviderKeys(next);
    const ok = saveProviderKeys(next);
    setKeySaveFailed(!ok);
    if (!ok) setStorageFull(true);
  };
  const activeProviderHasKey =
    tuning.provider === "openrouter"
      ? Boolean(providerKeys.openRouterApiKey.trim())
      : Boolean(providerKeys.geminiApiKey.trim());

  const inAppBrowserName = useMemo(
    () =>
      !IS_NATIVE && typeof navigator !== "undefined"
        ? detectInAppBrowser(navigator.userAgent)
        : null,
    []
  );
  const [inAppBannerDismissed, setInAppBannerDismissed] = useState(false);
  const buildLabel = `${__APP_VERSION__} (${__BUILD_SHA__})`;
  const [lastError, setLastError] = useState<string | null>(null);

  // Sync .dark class on <html> and <meta name="theme-color"> cleanly whenever theme changes
  useEffect(() => {
    const root = document.documentElement;
    if (uiPrefs.theme === "dark") {
      root.classList.add("dark");
    } else {
      root.classList.remove("dark");
    }
    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) {
      metaTheme.setAttribute(
        "content",
        uiPrefs.theme === "dark" ? "#080A12" : "#EEF2F8"
      );
    }
  }, [uiPrefs.theme]);

  // Tree filtering & selection
  const [filterMode, setFilterMode] = useState<FilterMode>("ALL");
  const [searchQuery, setSearchQuery] = useState("");
  const [activeTag, setActiveTag] = useState<string | null>(null);
  const [selectedMashupIds, setSelectedMashupIds] = useState<string[]>([]);

  // Right rail state (desktop persistent, mobile drawer)
  const [railTab, setRailTab] = useState<RailTab>("shortlist");
  const [mobileRailOpen, setMobileRailOpen] = useState(false);

  // Busy & notification state
  const [loadingMessage, setLoadingMessage] = useState<string | null>(null);
  const [isSharpening, setIsSharpening] = useState(false);
  const [isSynthesizing, setIsSynthesizing] = useState(false);
  const [toast, setToast] = useState<ToastState | null>(null);
  const [previousSeedDraft, setPreviousSeedDraft] = useState<string | null>(
    null
  );

  // Dialog & sheet state
  const [optionsOpen, setOptionsOpen] = useState(false);
  const [commandPaletteOpen, setCommandPaletteOpen] = useState(false);
  const [focusedCardId, setFocusedCardId] = useState<string | null>(null);
  const [isDictating, setIsDictating] = useState(false);
  const [skillsSheetState, setSkillsSheetState] = useState<{
    open: boolean;
    targetCard: IdeaCard | null;
  }>({ open: false, targetCard: null });
  const [manualComposerState, setManualComposerState] = useState<{
    open: boolean;
    parentCard: IdeaCard | null;
  }>({ open: false, parentCard: null });
  const [sessionSwitcherOpen, setSessionSwitcherOpen] = useState(false);
  const [createSessionOpen, setCreateSessionOpen] = useState(false);
  const [renameSessionOpen, setRenameSessionOpen] = useState(false);
  const [forgeSkillOpen, setForgeSkillOpen] = useState(false);
  const [banishTarget, setBanishTarget] = useState<IdeaCard | null>(null);
  const [errorDialog, setErrorDialog] = useState<{
    code: string;
    details: string;
    actionLabel?: string;
    onAction?: () => void;
  } | null>(null);
  const [exportDialogOpen, setExportDialogOpen] = useState(false);

  const treeScrollRef = useRef<HTMLDivElement | null>(null);
  const searchInputRef = useRef<HTMLInputElement | null>(null);
  const speechRecRef = useRef<{ stop: () => void } | null>(null);
  const aiAbortRef = useRef<AbortController | null>(null);
  const brandClicksRef = useRef<number[]>([]);
  const konamiBufferRef = useRef<string[]>([]);
  const burstTimerRef = useRef<number | null>(null);
  const toastTimerRef = useRef<number | null>(null);
  const undoActionRef = useRef<UndoAction | null>(null);
  const sessionsRef = useRef(sessions);
  sessionsRef.current = sessions;
  const customSkillsRef = useRef<CreativeSkill[]>([]);
  customSkillsRef.current = baseSkills.filter((s) => !s.builtIn);

  const speechSupported = useMemo(() => {
    if (typeof window === "undefined") return false;
    const w = window as unknown as {
      SpeechRecognition?: unknown;
      webkitSpeechRecognition?: unknown;
    };
    return Boolean(w.SpeechRecognition || w.webkitSpeechRecognition);
  }, []);

  useEffect(() => {
    return () => {
      if (toastTimerRef.current !== null) {
        window.clearTimeout(toastTimerRef.current);
      }
      if (burstTimerRef.current !== null) {
        window.clearTimeout(burstTimerRef.current);
      }
      speechRecRef.current?.stop();
      aiAbortRef.current?.abort();
      aiAbortRef.current = null;
    };
  }, []);

  const showToast = useCallback(
    (
      message: string,
      undoAction?: UndoAction,
      customAction?: { label: string; onAction: () => void; durationMs?: number }
    ) => {
      undoActionRef.current = undoAction ?? null;
      setToast({
        message,
        canUndo: Boolean(undoAction),
        actionLabel: customAction?.label,
        onAction: customAction?.onAction,
      });
      if (toastTimerRef.current !== null) {
        window.clearTimeout(toastTimerRef.current);
      }
      const duration =
        customAction?.durationMs ?? (undoAction ? 6000 : 3000);
      toastTimerRef.current = window.setTimeout(() => {
        setToast(null);
        undoActionRef.current = null;
        toastTimerRef.current = null;
      }, duration);
    },
    []
  );

  const activeSession = useMemo(() => {
    return sessions.find((s) => s.id === activeSessionId) ?? sessions[0];
  }, [sessions, activeSessionId]);

  const activeSessionIdRef = useRef(activeSession.id);
  activeSessionIdRef.current = activeSession.id;

  const activeSkill = useMemo(() => {
    return allSkills.find((s) => s.id === activeSkillId) ?? allSkills[0] ?? null;
  }, [allSkills, activeSkillId]);

  const DEFAULT_SEED_HEIGHT = 88;
  const MIN_SEED_HEIGHT = 64;
  const SEED_HEIGHT_STORAGE_KEY = "neural_deck_seed_height_v1";

  const clampSeedHeight = useCallback((h: number) => {
    const maxH =
      typeof window !== "undefined"
        ? Math.max(160, Math.min(360, Math.round(window.innerHeight * 0.45)))
        : 320;
    return Math.round(Math.max(MIN_SEED_HEIGHT, Math.min(maxH, h)));
  }, []);

  const [seedPromptInput, setSeedPromptInput] = useState<string>(
    () => activeSession?.seedPrompt ?? ""
  );
  const [seedBoxHeight, setSeedBoxHeight] = useState<number>(() => {
    try {
      const saved = Number(localStorage.getItem(SEED_HEIGHT_STORAGE_KEY));
      if (Number.isFinite(saved) && saved >= MIN_SEED_HEIGHT) {
        return clampSeedHeight(saved);
      }
    } catch {
      // Ignore storage errors
    }
    return DEFAULT_SEED_HEIGHT;
  });
  const seedTextareaRef = useRef<HTMLTextAreaElement | null>(null);
  const seedDragRef = useRef<{ startY: number; startHeight: number } | null>(
    null
  );

  useEffect(() => {
    if (seedTextareaRef.current) {
      seedTextareaRef.current.style.setProperty(
        "--seed-height",
        `${seedBoxHeight}px`
      );
    }
    try {
      localStorage.setItem(SEED_HEIGHT_STORAGE_KEY, String(seedBoxHeight));
    } catch {
      // Ignore storage errors
    }
  }, [seedBoxHeight]);

  useEffect(() => {
    const handleViewportResize = () => {
      setSeedBoxHeight((prev) => clampSeedHeight(prev));
    };
    window.addEventListener("resize", handleViewportResize);
    return () => window.removeEventListener("resize", handleViewportResize);
  }, [clampSeedHeight]);

  useEffect(() => {
    setSeedPromptInput(activeSession?.seedPrompt ?? "");
    setPreviousSeedDraft(null);
    setSearchQuery("");
    setActiveTag(null);
  }, [activeSession?.id]);

  // Cross-tab localStorage synchronization (PWA / web tabs; never writes back)
  useEffect(() => {
    if (IS_NATIVE) return;
    const handleStorage = (e: StorageEvent) => {
      if (e.storageArea && e.storageArea !== window.localStorage) return;
      const patch = reconcileStorageEvent(
        e.key,
        e.newValue,
        sessionsRef.current,
        customSkillsRef.current
      );
      if (!patch) return;

      if (patch.sessions && patch.sessions.length > 0) {
        const nextSessions = patch.sessions;
        const currentActiveId = activeSessionIdRef.current;
        const prevActive = sessionsRef.current.find(
          (s) => s.id === currentActiveId
        );
        sessionsRef.current = nextSessions;
        setSessions(nextSessions);

        if (!nextSessions.some((s) => s.id === currentActiveId)) {
          setActiveSessionIdState(nextSessions[0].id);
          setSelectedMashupIds([]);
          setFocusedCardId(null);
        } else {
          const updatedActive = nextSessions.find(
            (s) => s.id === currentActiveId
          );
          if (
            updatedActive &&
            prevActive &&
            updatedActive.seedPrompt !== prevActive.seedPrompt &&
            document.activeElement !== seedTextareaRef.current
          ) {
            setSeedPromptInput(updatedActive.seedPrompt);
          }
        }
      }

      if (patch.customSkills) {
        customSkillsRef.current = patch.customSkills;
        const nextBaseSkills = [...BUILT_IN_SKILLS, ...patch.customSkills];
        setBaseSkills(nextBaseSkills);
        setActiveSkillId((curr) => {
          if (curr === CHAOS_GREMLIN_SKILL.id) return curr;
          return nextBaseSkills.some((s) => s.id === curr)
            ? curr
            : nextBaseSkills[0]?.id ?? "skill_diverge_10x";
        });
      }

      if (patch.providerKeys) {
        setProviderKeys(patch.providerKeys);
        setKeySaveFailed(false);
      }

      if (patch.tuning) {
        setTuning(patch.tuning);
      }

      if (patch.uiPrefs) {
        setUiPrefs(patch.uiPrefs);
      }
    };

    window.addEventListener("storage", handleStorage);
    return () => window.removeEventListener("storage", handleStorage);
  }, []);

  const updateSessions = useCallback(
    (updater: (prev: BrainstormSession[]) => BrainstormSession[]) => {
      setSessions((prev) => {
        const next = updater(prev);
        const ok = saveSessions(next);
        queueMicrotask(() => setStorageFull(!ok));
        return next;
      });
    },
    []
  );

  const updateSessionById = useCallback(
    (
      sessionId: string,
      updater: (session: BrainstormSession) => BrainstormSession
    ) => {
      updateSessions((prev) =>
        prev.map((s) =>
          s.id === sessionId
            ? { ...updater(s), updatedAt: Date.now() }
            : s
        )
      );
    },
    [updateSessions]
  );

  const updateActiveSession = useCallback(
    (updater: (session: BrainstormSession) => BrainstormSession) => {
      updateSessionById(activeSession.id, updater);
    },
    [activeSession.id, updateSessionById]
  );

  const handleUndo = () => {
    const action = undoActionRef.current;
    if (!action) return;
    undoActionRef.current = null;

    if (action.type === "banish") {
      updateSessionById(action.sessionId, (s) => {
        const res = reviveGraveyardEntry(s, action.entryId);
        return res.revivedCount > 0
          ? { ...s, cards: res.cards, graveyard: res.graveyard }
          : s;
      });
    } else if (action.type === "delete") {
      updateSessionById(action.sessionId, (s) => {
        const existingIds = new Set(s.cards.map((c) => c.id));
        const candidates = action.cards.filter((c) => !existingIds.has(c.id));
        if (candidates.length === 0) return s;

        const restoredIds = new Set([
          ...existingIds,
          ...candidates.map((c) => c.id),
        ]);
        const toRestore = candidates.map((c) =>
          c.parentId && !restoredIds.has(c.parentId)
            ? { ...c, parentId: null, depth: 0 }
            : c
        );

        const anchorParentId = toRestore[0]?.parentId;
        const nextCards = [...s.cards];
        if (anchorParentId && existingIds.has(anchorParentId)) {
          const idx = nextCards.findIndex((c) => c.id === anchorParentId);
          if (idx >= 0) {
            nextCards[idx] = { ...nextCards[idx], collapsed: false };
            nextCards.splice(idx + 1, 0, ...toRestore);
            return { ...s, cards: nextCards };
          }
        }
        return { ...s, cards: [...toRestore, ...nextCards] };
      });
    } else if (action.type === "purge") {
      updateSessionById(action.sessionId, (s) =>
        s.graveyard.some((g) => g.id === action.entry.id)
          ? s
          : { ...s, graveyard: [action.entry, ...s.graveyard] }
      );
    }

    setToast(null);
    showToast("Action undone.");
  };

  const handleUpdateTuning = (next: DeckTuningConfig) => {
    setTuning(next);
    saveTuningConfig(next);
  };

  const handleUpdatePrefs = (next: UiPreferences) => {
    setUiPrefs(next);
    saveUiPreferences(next);
  };

  // Fetch OpenRouter model catalog lazily when Options opens
  useEffect(() => {
    if (!optionsOpen || modelsLoadedRef.current || modelsLoadingRef.current) return;
    modelsLoadingRef.current = true;
    fetchOpenRouterModels()
      .then((res) => {
        if (res.featured.length > 0) setFeaturedModels(res.featured);
        if (res.models.length > 0) setOpenRouterModels(res.models);
        if (res.live) {
          modelsLoadedRef.current = true;
        }
      })
      .catch(() => {
        // Keep curated fallback models on offline/network error
      })
      .finally(() => {
        modelsLoadingRef.current = false;
      });
  }, [optionsOpen]);

  const handleCopyDiagnostics = async (): Promise<boolean> => {
    const activeModel =
      tuning.provider === "openrouter"
        ? tuning.openRouterModel
        : getGeminiPresetInfo(tuning.reasoningPreset).model;
    const persistedKeys = loadProviderKeys();
    const report = buildDiagnosticsReport({
      appVersion: __APP_VERSION__,
      buildSha: __BUILD_SHA__,
      isNative: IS_NATIVE,
      isStandalone: isStandaloneDisplayMode(),
      inAppBrowser: inAppBrowserName,
      isOnline: typeof navigator !== "undefined" ? navigator.onLine : true,
      provider: tuning.provider,
      activeModel,
      hasGeminiKey: Boolean(persistedKeys.geminiApiKey),
      hasOpenRouterKey: Boolean(persistedKeys.openRouterApiKey),
      sessionCount: sessions.length,
      storageApproxKb: Math.round(estimateLocalStorageBytes() / 1024),
      storageFull,
      lastError,
    });
    try {
      await copyText(report);
      showToast("Copied diagnostics (no API keys included).");
      return true;
    } catch {
      showToast("Clipboard unavailable.");
      return false;
    }
  };

  const handleExportBackupJson = async () => {
    // Provider API keys live in a separate storage slot and are intentionally not included.
    const payload = {
      exportedAt: new Date().toISOString(),
      sessions,
      customSkills: loadCustomSkills(),
      tuning,
      uiPrefs,
    };
    try {
      const result = await saveTextFile(
        `neural-deck-backup-${new Date().toISOString().slice(0, 10)}.json`,
        JSON.stringify(payload, null, 2),
        "application/json"
      );
      if (result === "downloaded") showToast("Downloaded local JSON backup.");
      else if (result === "shared") showToast("Backup ready to save or share.");
    } catch (err) {
      setErrorDialog({
        code: "Backup Failed",
        details: err instanceof Error ? err.message : "Could not export backup.",
      });
    }
  };

  const handleImportBackupJson = (
    payload: ParsedBackupPayload,
    mode: BackupImportMode
  ) => {
    const merged = mergeBackupData(
      sessions,
      loadCustomSkills(),
      payload,
      mode
    );
    const sessionsOk = saveSessions(merged.sessions);
    const skillsOk = saveCustomSkills(merged.customSkills);
    setStorageFull(!(sessionsOk && skillsOk));
    setSessions(merged.sessions);
    setBaseSkills(loadAllSkills());

    const resolvedPrefs = resolveImportedPreferences(
      tuning,
      uiPrefs,
      payload,
      mode
    );
    if (mode === "replace") {
      setTuning(resolvedPrefs.tuning);
      saveTuningConfig(resolvedPrefs.tuning);
      setUiPrefs(resolvedPrefs.uiPrefs);
      saveUiPreferences(resolvedPrefs.uiPrefs);
    }

    if (
      mode === "replace" ||
      !merged.sessions.some((s) => s.id === activeSessionId)
    ) {
      const nextActive = merged.sessions[0];
      if (nextActive) {
        setActiveSessionIdState(nextActive.id);
        setActiveSessionId(nextActive.id);
        setSelectedMashupIds([]);
        setFocusedCardId(null);
        if (mode === "replace") {
          setSeedPromptInput(nextActive.seedPrompt);
          setPreviousSeedDraft(null);
        }
      }
    }

    if (mode === "replace") {
      showToast(
        `Restored ${merged.sessions.length} ${
          merged.sessions.length === 1 ? "session" : "sessions"
        } & ${merged.customSkills.length} custom ${
          merged.customSkills.length === 1 ? "skill" : "skills"
        }.`
      );
    } else {
      const parts: string[] = [];
      if (merged.stats.addedSessions > 0)
        parts.push(`+${merged.stats.addedSessions} new`);
      if (merged.stats.updatedSessions > 0)
        parts.push(`${merged.stats.updatedSessions} updated`);
      if (merged.stats.addedSkills > 0)
        parts.push(`+${merged.stats.addedSkills} skills`);
      showToast(
        parts.length > 0
          ? `Merged backup (${parts.join(", ")}).`
          : "Backup already up to date — no newer sessions found."
      );
    }
  };

  /* --- Overclock Easter Egg (Cartridge Blowout) --- */

  const coolDownOverclock = useCallback(() => {
    setOverclockActive(false);
    saveOverclockUnlocked(false);
    playCoolDownTone();
    setActiveSkillId((curr) =>
      curr === CHAOS_GREMLIN_SKILL.id
        ? baseSkills[0]?.id ?? "skill_diverge_10x"
        : curr
    );
    showToast("Deck cooled down. Hardware clock nominal.");
  }, [baseSkills, showToast]);

  const engageOverclock = useCallback(() => {
    setOverclockActive(true);
    saveOverclockUnlocked(true);
    playOverclockFanfare();
    setOverclockBurst(true);
    if (burstTimerRef.current !== null) {
      window.clearTimeout(burstTimerRef.current);
    }
    burstTimerRef.current = window.setTimeout(() => {
      setOverclockBurst(false);
      burstTimerRef.current = null;
    }, 800);
    showToast(
      "CARTRIDGE DUST CLEARED // OVERCLOCK ENGAGED — [CHAOS_GREMLIN] UNLOCKED",
      undefined,
      {
        label: "Cool Down",
        onAction: () => coolDownOverclock(),
        durationMs: 6500,
      }
    );
  }, [coolDownOverclock, showToast]);

  const handleToggleOverclock = useCallback(() => {
    if (overclockActive) coolDownOverclock();
    else engageOverclock();
  }, [overclockActive, coolDownOverclock, engageOverclock]);

  const handleBrandClick = () => {
    const now = Date.now();
    const recent = [...brandClicksRef.current, now].filter(
      (t) => now - t < 2500
    );
    brandClicksRef.current = recent;
    if (recent.length >= 5) {
      brandClicksRef.current = [];
      if (overclockActive) {
        coolDownOverclock();
      } else {
        engageOverclock();
      }
    }
  };

  /* --- Voice-to-Seed Dictation (Web Speech API, feature-detected) --- */

  const handleToggleVoiceDictation = () => {
    if (isDictating) {
      speechRecRef.current?.stop();
      speechRecRef.current = null;
      setIsDictating(false);
      return;
    }

    type SpeechRecCtor = new () => {
      continuous: boolean;
      interimResults: boolean;
      lang: string;
      onresult: ((ev: {
        resultIndex: number;
        results: ArrayLike<{
          isFinal: boolean;
          0: { transcript: string };
        }>;
      }) => void) | null;
      onerror: ((ev: { error?: string }) => void) | null;
      onend: (() => void) | null;
      start: () => void;
      stop: () => void;
    };

    const w = window as unknown as {
      SpeechRecognition?: SpeechRecCtor;
      webkitSpeechRecognition?: SpeechRecCtor;
    };
    const Ctor = w.SpeechRecognition ?? w.webkitSpeechRecognition;
    if (!Ctor) {
      showToast("Voice dictation is not supported in this browser.");
      return;
    }

    try {
      const rec = new Ctor();
      rec.continuous = true;
      rec.interimResults = false;
      rec.lang = navigator.language || "en-US";
      rec.onresult = (ev) => {
        let spoken = "";
        for (let i = ev.resultIndex; i < ev.results.length; i++) {
          const res = ev.results[i];
          if (res.isFinal && res[0]?.transcript) {
            spoken += `${res[0].transcript.trim()} `;
          }
        }
        const chunk = spoken.trim();
        if (!chunk) return;
        setSeedPromptInput((prev) => {
          const next = prev.trim() ? `${prev.trim()} ${chunk}` : chunk;
          updateActiveSession((s) => ({ ...s, seedPrompt: next }));
          return next;
        });
      };
      rec.onerror = (ev) => {
        setIsDictating(false);
        speechRecRef.current = null;
        if (ev.error && ev.error !== "aborted" && ev.error !== "no-speech") {
          showToast("Voice capture paused — check microphone permission.");
        }
      };
      rec.onend = () => {
        setIsDictating(false);
        speechRecRef.current = null;
      };
      speechRecRef.current = rec;
      rec.start();
      setIsDictating(true);
    } catch {
      setIsDictating(false);
      speechRecRef.current = null;
      showToast("Could not start voice dictation.");
    }
  };

  const starredCards = useMemo(
    () => activeSession.cards.filter((c) => c.starred),
    [activeSession.cards]
  );

  const isFlatView =
    filterMode !== "ALL" || searchQuery.trim().length > 0 || activeTag !== null;

  const visibleCards = useMemo(() => {
    return buildVisibleTree(
      activeSession.cards,
      filterMode,
      searchQuery,
      activeTag
    );
  }, [activeSession.cards, filterMode, searchQuery, activeTag]);

  const cardMeta = useMemo(
    () => buildCardMetaMaps(activeSession.cards),
    [activeSession.cards]
  );

  const selectedMashupSet = useMemo(
    () => new Set(selectedMashupIds),
    [selectedMashupIds]
  );

  const isAnyAiBusy = Boolean(loadingMessage) || isSharpening || isSynthesizing;
  const activeAiStatus =
    loadingMessage ??
    (isSharpening
      ? "Sharpening seed prompt..."
      : isSynthesizing
      ? "Synthesizing decision brief..."
      : null);

  const ensureActiveProviderKey = useCallback((): boolean => {
    if (activeProviderHasKey) return true;
    setOptionsOpen(true);
    showToast(
      "Add a free Gemini key or OpenRouter key in Options to start generating ideas."
    );
    return false;
  }, [activeProviderHasKey, showToast]);

  const beginAiRequest = useCallback((): AbortSignal => {
    aiAbortRef.current?.abort();
    const controller = new AbortController();
    aiAbortRef.current = controller;
    return controller.signal;
  }, []);

  const cancelActiveAiRequest = useCallback(() => {
    const controller = aiAbortRef.current;
    aiAbortRef.current = null;
    controller?.abort();
  }, []);

  const handleAiError = useCallback(
    (code: string, err: unknown, fallbackMessage: string) => {
      if (isRequestCancelledError(err)) {
        showToast("AI request cancelled.");
        return;
      }
      const rawDetails =
        err instanceof Error && err.message ? err.message : fallbackMessage;
      const details = redactSecrets(rawDetails);
      setLastError(details);
      setErrorDialog({
        code,
        details,
        ...(isAuthOrBillingError(details)
          ? {
              actionLabel: "Open AI Setup",
              onAction: () => {
                setErrorDialog(null);
                setOptionsOpen(true);
              },
            }
          : {}),
      });
    },
    [showToast]
  );

  /* --- AI Operations --- */

  const sparkRootIdeas = async (overridePrompt?: string) => {
    if (isAnyAiBusy) return;
    if (!ensureActiveProviderKey()) return;
    const seed = (overridePrompt ?? seedPromptInput).trim();
    if (!seed) {
      showToast("Enter a seed idea in the bottom dock first.");
      return;
    }

    const targetSessionId = activeSession.id;
    const targetConstraints = activeSession.sessionConstraints;
    const targetGraveyard = getActiveGraveyardEntries(activeSession);

    if (overridePrompt !== undefined) {
      setSeedPromptInput(seed);
    }
    updateSessionById(targetSessionId, (s) => ({ ...s, seedPrompt: seed }));

    const badge = activeSkill?.badge ?? "SEED";
    setLoadingMessage(`Sparking root ideas with [${badge}]...`);
    const signal = beginAiRequest();
    try {
      const generated = await generateSeedIdeas(
        tuning,
        seed,
        targetConstraints,
        activeSkill,
        targetGraveyard,
        signal
      );
      if (signal.aborted) {
        showToast("AI request cancelled.");
        return;
      }
      updateSessionById(targetSessionId, (s) => ({
        ...s,
        seedPrompt: seed,
        cards: [...generated, ...s.cards],
      }));
      if (activeSessionIdRef.current === targetSessionId) {
        setFilterMode("ALL");
        setSearchQuery("");
        setActiveTag(null);
        requestAnimationFrame(() => {
          treeScrollRef.current?.scrollTo({ top: 0, behavior: "smooth" });
        });
      }
    } catch (err) {
      handleAiError("Spark Failed", err, "Unexpected AI request error");
    } finally {
      if (aiAbortRef.current?.signal === signal) {
        aiAbortRef.current = null;
      }
      setLoadingMessage(null);
    }
  };

  const handleSharpenSeed = async () => {
    if (isAnyAiBusy) return;
    if (!ensureActiveProviderKey()) return;
    const raw = seedPromptInput.trim();
    if (!raw) {
      showToast("Type a rough seed idea first to sharpen it.");
      return;
    }
    const targetSessionId = activeSession.id;
    const targetConstraints = activeSession.sessionConstraints;
    const targetGraveyard = getActiveGraveyardEntries(activeSession);

    setIsSharpening(true);
    const signal = beginAiRequest();
    try {
      const sharpened = await sharpenSeedPrompt(
        tuning,
        raw,
        targetConstraints,
        targetGraveyard,
        signal
      );
      if (signal.aborted) {
        showToast("AI request cancelled.");
        return;
      }
      updateSessionById(targetSessionId, (s) => ({ ...s, seedPrompt: sharpened }));
      if (activeSessionIdRef.current === targetSessionId) {
        setPreviousSeedDraft(raw);
        setSeedPromptInput(sharpened);
      }
      showToast("Seed sharpened. Ready to spark.");
    } catch (err) {
      handleAiError("Sharpen Failed", err, "Could not sharpen seed prompt");
    } finally {
      if (aiAbortRef.current?.signal === signal) {
        aiAbortRef.current = null;
      }
      setIsSharpening(false);
    }
  };

  const branchCardWithSkill = async (
    parent: IdeaCard,
    skill: CreativeSkill,
    steeringNote?: string
  ) => {
    if (isAnyAiBusy) return;
    if (!ensureActiveProviderKey()) return;
    const targetSessionId = activeSession.id;
    const targetSeed = activeSession.seedPrompt;
    const targetConstraints = activeSession.sessionConstraints;
    const targetGraveyard = getActiveGraveyardEntries(activeSession);
    const ancestorPath = getAncestorPath(activeSession.cards, parent.id);
    const existingChildren = getExistingChildTitles(
      activeSession.cards,
      parent.id
    );

    updateSessionById(targetSessionId, (s) => ({
      ...s,
      cards: s.cards.map((c) =>
        c.id === parent.id ? { ...c, collapsed: false } : c
      ),
    }));

    setLoadingMessage(
      steeringNote
        ? `Branching "${parent.title}" with steering...`
        : `Branching "${parent.title}" via [${skill.badge}]...`
    );
    const signal = beginAiRequest();
    try {
      const children = await branchFromCard(
        tuning,
        parent,
        ancestorPath,
        existingChildren,
        targetSeed,
        targetConstraints,
        skill,
        targetGraveyard,
        steeringNote,
        signal
      );
      if (signal.aborted) {
        showToast("AI request cancelled.");
        return;
      }
      updateSessionById(targetSessionId, (s) => {
        const idx = s.cards.findIndex((c) => c.id === parent.id);
        const nextCards = [...s.cards];
        if (idx >= 0) {
          nextCards.splice(idx + 1, 0, ...children);
        } else {
          const orphanRoots = children.map((c) => ({
            ...c,
            parentId: null,
            depth: 0,
          }));
          nextCards.unshift(...orphanRoots);
        }
        return { ...s, cards: nextCards };
      });
      if (activeSessionIdRef.current === targetSessionId) {
        setFilterMode("ALL");
        setSearchQuery("");
        setActiveTag(null);
      }
    } catch (err) {
      handleAiError("Branch Failed", err, "Unexpected AI request error");
    } finally {
      if (aiAbortRef.current?.signal === signal) {
        aiAbortRef.current = null;
      }
      setLoadingMessage(null);
    }
  };

  const executeMashup = async () => {
    if (isAnyAiBusy) return;
    if (!ensureActiveProviderKey()) return;
    if (selectedMashupIds.length < 2) {
      showToast("Select at least 2 idea cards with [+ Splice] to fuse them.");
      return;
    }

    const targetSessionId = activeSession.id;
    const targetSeed = activeSession.seedPrompt;
    const targetConstraints = activeSession.sessionConstraints;
    const targetGraveyard = getActiveGraveyardEntries(activeSession);

    const selectedCards: IdeaCard[] = [];
    for (const id of selectedMashupIds) {
      const found = findCardById(activeSession.cards, id);
      if (found) selectedCards.push(found);
    }
    if (selectedCards.length < 2) return;

    setLoadingMessage(`Splicing ${selectedCards.length} ideas into hybrids...`);
    const signal = beginAiRequest();
    try {
      const hybrids = await mashupCards(
        tuning,
        selectedCards,
        targetSeed,
        targetConstraints,
        targetGraveyard,
        signal
      );
      if (signal.aborted) {
        showToast("AI request cancelled.");
        return;
      }
      const anchor = selectedCards[0];
      updateSessionById(targetSessionId, (s) => {
        const nextCards = s.cards.map((c) =>
          c.id === anchor.id ? { ...c, collapsed: false } : c
        );
        const idx = nextCards.findIndex((c) => c.id === anchor.id);
        if (idx >= 0) {
          nextCards.splice(idx + 1, 0, ...hybrids);
        } else {
          const orphanRoots = hybrids.map((c) => ({
            ...c,
            parentId: null,
            depth: 0,
          }));
          nextCards.unshift(...orphanRoots);
        }
        return { ...s, cards: nextCards };
      });
      if (activeSessionIdRef.current === targetSessionId) {
        setSelectedMashupIds([]);
        setFilterMode("ALL");
        setSearchQuery("");
        setActiveTag(null);
      }
    } catch (err) {
      handleAiError("Splice Failed", err, "Unexpected AI request error");
    } finally {
      if (aiAbortRef.current?.signal === signal) {
        aiAbortRef.current = null;
      }
      setLoadingMessage(null);
    }
  };

  const handleSynthesizeBrief = async (format: BriefFormat) => {
    if (isAnyAiBusy) return;
    if (!ensureActiveProviderKey()) return;
    if (starredCards.length === 0) {
      showToast("Star at least one idea card first.");
      return;
    }
    const targetSessionId = activeSession.id;
    const targetFinalists = starredCards;
    const targetSeed = activeSession.seedPrompt;
    const targetConstraints = activeSession.sessionConstraints;
    const targetGraveyard = getActiveGraveyardEntries(activeSession);

    setIsSynthesizing(true);
    const signal = beginAiRequest();
    try {
      const brief = await synthesizeConvergenceBrief(
        tuning,
        format,
        targetFinalists,
        targetSeed,
        targetConstraints,
        targetGraveyard,
        signal
      );
      if (signal.aborted) {
        showToast("AI request cancelled.");
        return;
      }
      updateSessionById(targetSessionId, (s) => ({ ...s, brief }));
      showToast("Decision brief synthesized.");
    } catch (err) {
      handleAiError("Synthesis Failed", err, "Could not synthesize brief");
    } finally {
      if (aiAbortRef.current?.signal === signal) {
        aiAbortRef.current = null;
      }
      setIsSynthesizing(false);
    }
  };

  /* --- Human Authoring & Card Actions --- */

  const handleCreateManualCard = (payload: {
    parentId: string | null;
    title: string;
    summary: string;
    rationale: string;
    tags: string[];
  }) => {
    const parent = payload.parentId
      ? findCardById(activeSession.cards, payload.parentId)
      : null;

    const newCard: IdeaCard = {
      id: generateId(),
      parentId: parent ? parent.id : null,
      depth: parent ? parent.depth + 1 : 0,
      title: payload.title,
      summary: payload.summary,
      rationale: payload.rationale,
      skillBadge: "HUMAN",
      accentColor: "#39FF88",
      tags: payload.tags,
      starred: false,
      collapsed: false,
      createdAt: Date.now(),
      author: "human",
    };

    updateActiveSession((s) => {
      const nextCards = s.cards.map((c) =>
        parent && c.id === parent.id ? { ...c, collapsed: false } : c
      );
      if (parent) {
        const idx = nextCards.findIndex((c) => c.id === parent.id);
        if (idx >= 0) {
          nextCards.splice(idx + 1, 0, newCard);
          return { ...s, cards: nextCards };
        }
      }
      return { ...s, cards: [newCard, ...nextCards] };
    });

    setFilterMode("ALL");
    setSearchQuery("");
    setActiveTag(null);
    showToast(`Added "${payload.title}" to tree.`);
  };

  const handleSaveCardEdit = (
    cardId: string,
    patch: { title: string; summary: string; rationale: string; tags: string[] }
  ) => {
    updateActiveSession((s) => ({
      ...s,
      cards: s.cards.map((c) => (c.id === cardId ? { ...c, ...patch } : c)),
    }));
    showToast("Idea updated.");
  };

  const handleUpdateRatings = (cardId: string, ratings: IdeaRatings) => {
    updateActiveSession((s) => ({
      ...s,
      cards: s.cards.map((c) => (c.id === cardId ? { ...c, ratings } : c)),
    }));
  };

  const handleToggleCollapse = (card: IdeaCard) => {
    updateActiveSession((s) => ({
      ...s,
      cards: s.cards.map((c) =>
        c.id === card.id ? { ...c, collapsed: !c.collapsed } : c
      ),
    }));
  };

  const handleToggleStar = (card: IdeaCard) => {
    updateActiveSession((s) => ({
      ...s,
      cards: s.cards.map((c) =>
        c.id === card.id ? { ...c, starred: !c.starred } : c
      ),
    }));
  };

  const handleToggleSelectMashup = (card: IdeaCard) => {
    setSelectedMashupIds((prev) =>
      prev.includes(card.id)
        ? prev.filter((id) => id !== card.id)
        : [...prev, card.id]
    );
  };

  const handleClickTag = (tag: string) => {
    const norm = normalizeTag(tag);
    setActiveTag((prev) => (prev === norm ? null : norm));
  };

  const handleCopyCard = async (card: IdeaCard) => {
    const text =
      `[${card.skillBadge}] ${card.title}\n${card.summary}` +
      (card.rationale ? `\nWhy: ${card.rationale}` : "");
    try {
      await copyText(text);
      showToast("Copied idea to clipboard.");
    } catch {
      showToast("Clipboard unavailable.");
    }
  };

  const handleCopyBrief = async (brief: SynthesizedBrief) => {
    const text = [
      `# ${brief.title}`,
      `> ${brief.verdict}`,
      "",
      ...brief.sections.flatMap((s) => [`## ${s.heading}`, s.body, ""]),
      ...(brief.nextActions.length > 0
        ? ["## Next Actions", ...brief.nextActions.map((a) => `- ${a}`)]
        : []),
    ].join("\n");
    try {
      await copyText(text);
      showToast("Copied decision brief to clipboard.");
    } catch {
      showToast("Clipboard unavailable.");
    }
  };

  const handleBanishConfirm = (
    card: IdeaCard,
    reasonCode: string,
    customRule: string
  ) => {
    const targetSessionId = activeSession.id;
    const { cards, graveyard, removedIds } = banishCardSubtree(
      activeSession,
      card,
      reasonCode,
      customRule
    );
    const archivedCards = activeSession.cards.filter((c) =>
      removedIds.has(c.id)
    );
    setSelectedMashupIds((prev) => prev.filter((id) => !removedIds.has(id)));
    updateSessionById(targetSessionId, (s) => ({ ...s, cards, graveyard }));

    const removedCount = removedIds.size;
    if (reasonCode !== "DELETE_ONLY") {
      const createdEntry = graveyard[0];
      showToast(
        removedCount > 1
          ? `Banished "${card.title}" + ${removedCount - 1} child ideas.`
          : `Banished "${card.title}" to Graveyard.`,
        createdEntry
          ? { type: "banish", sessionId: targetSessionId, entryId: createdEntry.id }
          : undefined
      );
    } else {
      showToast(
        removedCount > 1
          ? `Deleted "${card.title}" + ${removedCount - 1} child ideas.`
          : `Deleted "${card.title}".`,
        archivedCards.length > 0
          ? { type: "delete", sessionId: targetSessionId, cards: archivedCards }
          : undefined
      );
    }
  };

  /* --- Graveyard Actions --- */

  const handleToggleGraveMute = (entryId: string) => {
    updateActiveSession((s) => ({
      ...s,
      graveyard: s.graveyard.map((g) =>
        g.id === entryId ? { ...g, activeInPrompts: !g.activeInPrompts } : g
      ),
    }));
  };

  const handleReviveGraveEntry = (entry: GraveyardEntry) => {
    const { cards, graveyard, revivedCount } = reviveGraveyardEntry(
      activeSession,
      entry.id
    );
    updateActiveSession((s) => ({ ...s, cards, graveyard }));
    showToast(
      revivedCount > 1
        ? `Revived branch (${revivedCount} ideas) back to tree.`
        : "Idea revived back to tree."
    );
  };

  const handlePurgeGraveEntry = (entryId: string) => {
    const targetSessionId = activeSession.id;
    const removedEntry = activeSession.graveyard.find((g) => g.id === entryId);
    updateSessionById(targetSessionId, (s) => ({
      ...s,
      graveyard: s.graveyard.filter((g) => g.id !== entryId),
    }));
    showToast(
      "Graveyard entry purged.",
      removedEntry
        ? { type: "purge", sessionId: targetSessionId, entry: removedEntry }
        : undefined
    );
  };

  /* --- Skills Actions --- */

  const handleSelectSkill = (
    skill: CreativeSkill,
    targetCard: IdeaCard | null
  ) => {
    setActiveSkillId(skill.id);
    if (targetCard) {
      branchCardWithSkill(targetCard, skill);
    }
  };

  const handleForgeCustomSkill = (
    name: string,
    badge: string,
    systemInstruction: string
  ) => {
    const custom: CreativeSkill = {
      id: `custom_${generateId()}`,
      name,
      badge,
      subtitle:
        systemInstruction.length > 70
          ? `${systemInstruction.slice(0, 67)}...`
          : systemInstruction,
      systemInstruction,
      accentColor: "#39FF88",
      outputCount: 3,
      builtIn: false,
    };
    const customs = [...loadCustomSkills(), custom];
    const ok = saveCustomSkills(customs);
    setStorageFull(!ok);
    if (!ok) {
      showToast("Storage full — export a JSON backup before closing.");
      return;
    }
    setBaseSkills(loadAllSkills());
    showToast(`Forged custom skill [${badge}].`);
  };

  const handleDeleteCustomSkill = (skillId: string) => {
    const customs = loadCustomSkills().filter((s) => s.id !== skillId);
    const ok = saveCustomSkills(customs);
    setStorageFull(!ok);
    const updated = loadAllSkills();
    setBaseSkills(updated);
    if (activeSkillId === skillId && updated.length > 0) {
      setActiveSkillId(updated[0].id);
    }
  };

  /* --- Session Actions --- */

  const handleSelectSession = (sessionId: string) => {
    setActiveSessionIdState(sessionId);
    setActiveSessionId(sessionId);
    setSelectedMashupIds([]);
  };

  const handleCreateSession = (rawName: string) => {
    let name = rawName.trim().toUpperCase().replace(/\s+/g, "_");
    if (!name) {
      name = `SESSION_0${sessions.length + 1}`;
    }
    const created: BrainstormSession = {
      id: generateId(),
      title: name,
      seedPrompt: "",
      sessionConstraints: "",
      updatedAt: Date.now(),
      cards: [],
      graveyard: [],
      brief: null,
    };
    updateSessions((prev) => [created, ...prev]);
    setActiveSessionIdState(created.id);
    setActiveSessionId(created.id);
    setSelectedMashupIds([]);
    setSeedPromptInput("");
  };

  const handleRenameSession = (rawName: string) => {
    const name = rawName.trim().toUpperCase().replace(/\s+/g, "_");
    if (!name) return;
    updateActiveSession((s) => ({ ...s, title: name }));
  };

  const handleDeleteCurrentSession = () => {
    if (sessions.length <= 1) return;
    const deletedTitle = activeSession.title;
    const deletedId = activeSession.id;
    const remaining = sessions.filter((s) => s.id !== deletedId);
    if (remaining.length === 0) return;
    updateSessions((prev) => prev.filter((s) => s.id !== deletedId));
    setActiveSessionIdState(remaining[0].id);
    setActiveSessionId(remaining[0].id);
    setSelectedMashupIds([]);
    showToast(`Deleted session "${deletedTitle}".`);
  };

  /* --- Export Markdown --- */

  const exportedMarkdown = useMemo(
    () => sessionToMarkdown(activeSession),
    [activeSession]
  );

  const handleDownloadMarkdown = async () => {
    const fileName = toSafeFileName(activeSession.title, "md");
    try {
      const result = await saveTextFile(fileName, exportedMarkdown, "text/markdown");
      if (result === "downloaded") showToast(`Downloaded ${fileName}`);
      else if (result === "shared") showToast(`${fileName} ready to save or share.`);
    } catch (err) {
      setErrorDialog({
        code: "Export Failed",
        details: err instanceof Error ? err.message : "Could not export Markdown.",
      });
    }
  };

  /* --- Android hardware/gesture back: close the topmost overlay first --- */

  const closeTopOverlayRef = useRef<() => boolean>(() => false);
  useEffect(() => {
    const close = (fn: () => void) => {
      fn();
      return true;
    };
    // Ordered topmost-first: dialogs that can open on top of sheets come earlier.
    closeTopOverlayRef.current = () => {
      if (errorDialog) return close(() => setErrorDialog(null));
      if (commandPaletteOpen) return close(() => setCommandPaletteOpen(false));
      if (banishTarget) return close(() => setBanishTarget(null));
      if (forgeSkillOpen) return close(() => setForgeSkillOpen(false));
      if (createSessionOpen) return close(() => setCreateSessionOpen(false));
      if (renameSessionOpen) return close(() => setRenameSessionOpen(false));
      if (sessionSwitcherOpen) return close(() => setSessionSwitcherOpen(false));
      if (manualComposerState.open)
        return close(() => setManualComposerState({ open: false, parentCard: null }));
      if (exportDialogOpen) return close(() => setExportDialogOpen(false));
      if (skillsSheetState.open)
        return close(() => setSkillsSheetState({ open: false, targetCard: null }));
      if (optionsOpen) return close(() => setOptionsOpen(false));
      if (mobileRailOpen) return close(() => setMobileRailOpen(false));
      return false;
    };
  });

  const scrollCardIntoView = useCallback((cardId: string) => {
    window.requestAnimationFrame(() => {
      const container = treeScrollRef.current;
      if (!container) return;
      const el = container.querySelector<HTMLElement>(
        `[data-card-id="${CSS.escape(cardId)}"]`
      );
      el?.scrollIntoView({ block: "nearest", behavior: "smooth" });
    });
  }, []);

  const handleJumpToCard = useCallback(
    (cardId: string) => {
      setFilterMode("ALL");
      setSearchQuery("");
      setActiveTag(null);
      setFocusedCardId(cardId);
      scrollCardIntoView(cardId);
    },
    [scrollCardIntoView]
  );

  // Desktop keyboard velocity + Ctrl/Cmd+K Command Deck + Konami Code listener
  const keyboardHandlersRef = useRef<{
    hasOpenModal: boolean;
    visibleCards: IdeaCard[];
    focusedCardId: string | null;
    isFlatView: boolean;
    isAnyAiBusy: boolean;
    activeSkill: CreativeSkill | null;
    onQuickBranch: (card: IdeaCard) => void;
    onToggleStar: (card: IdeaCard) => void;
    onToggleSplice: (card: IdeaCard) => void;
    onToggleCollapse: (card: IdeaCard) => void;
    onEngageOverclock: () => void;
  }>({
    hasOpenModal: false,
    visibleCards: [],
    focusedCardId: null,
    isFlatView: false,
    isAnyAiBusy: false,
    activeSkill: null,
    onQuickBranch: () => {},
    onToggleStar: () => {},
    onToggleSplice: () => {},
    onToggleCollapse: () => {},
    onEngageOverclock: () => {},
  });

  keyboardHandlersRef.current = {
    hasOpenModal: Boolean(
      errorDialog ||
        commandPaletteOpen ||
        banishTarget ||
        forgeSkillOpen ||
        createSessionOpen ||
        renameSessionOpen ||
        sessionSwitcherOpen ||
        manualComposerState.open ||
        exportDialogOpen ||
        skillsSheetState.open ||
        optionsOpen ||
        mobileRailOpen
    ),
    visibleCards,
    focusedCardId,
    isFlatView,
    isAnyAiBusy,
    activeSkill,
    onQuickBranch: (card) => {
      if (activeSkill && !isAnyAiBusy) branchCardWithSkill(card, activeSkill);
    },
    onToggleStar: handleToggleStar,
    onToggleSplice: handleToggleSelectMashup,
    onToggleCollapse: handleToggleCollapse,
    onEngageOverclock: engageOverclock,
  };

  useEffect(() => {
    const isTypingTarget = (target: EventTarget | null): boolean => {
      if (!(target instanceof HTMLElement)) return false;
      const tag = target.tagName;
      return (
        tag === "INPUT" ||
        tag === "TEXTAREA" ||
        tag === "SELECT" ||
        target.isContentEditable
      );
    };

    const handleGlobalKeyDown = (e: KeyboardEvent) => {
      const state = keyboardHandlersRef.current;

      // Cmd/Ctrl+K always opens/toggles the Command Deck
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        setCommandPaletteOpen((prev) => !prev);
        return;
      }

      if (e.metaKey || e.ctrlKey || e.altKey) return;
      if (state.hasOpenModal || isTypingTarget(e.target)) return;

      // Track Konami sequence outside inputs/modals
      const konami = advanceKonamiBuffer(konamiBufferRef.current, e.key);
      konamiBufferRef.current = konami.nextBuffer;
      if (konami.matched) {
        e.preventDefault();
        state.onEngageOverclock();
        return;
      }

      const key = e.key.toLowerCase();

      if (e.key === "/") {
        e.preventDefault();
        searchInputRef.current?.focus();
        return;
      }

      if (key === "n") {
        e.preventDefault();
        setManualComposerState({ open: true, parentCard: null });
        return;
      }

      if (e.key === "Escape" && state.focusedCardId) {
        setFocusedCardId(null);
        return;
      }

      const list = state.visibleCards;
      if (list.length === 0) return;

      if (key === "j" || e.key === "ArrowDown") {
        e.preventDefault();
        const currIdx = state.focusedCardId
          ? list.findIndex((c) => c.id === state.focusedCardId)
          : -1;
        const nextCard = list[Math.min(list.length - 1, currIdx + 1)];
        if (nextCard) {
          setFocusedCardId(nextCard.id);
          scrollCardIntoView(nextCard.id);
        }
        return;
      }

      if (key === "k" || e.key === "ArrowUp") {
        e.preventDefault();
        const currIdx = state.focusedCardId
          ? list.findIndex((c) => c.id === state.focusedCardId)
          : list.length;
        const prevCard = list[Math.max(0, currIdx - 1)];
        if (prevCard) {
          setFocusedCardId(prevCard.id);
          scrollCardIntoView(prevCard.id);
        }
        return;
      }

      const focusedCard = state.focusedCardId
        ? list.find((c) => c.id === state.focusedCardId) ?? null
        : null;
      if (!focusedCard) return;

      if (key === "s") {
        e.preventDefault();
        state.onToggleStar(focusedCard);
      } else if (key === "x") {
        e.preventDefault();
        state.onToggleSplice(focusedCard);
      } else if (key === "b") {
        e.preventDefault();
        state.onQuickBranch(focusedCard);
      } else if (key === "c" && !state.isFlatView) {
        e.preventDefault();
        state.onToggleCollapse(focusedCard);
      }
    };

    window.addEventListener("keydown", handleGlobalKeyDown);
    return () => window.removeEventListener("keydown", handleGlobalKeyDown);
  }, [scrollCardIntoView]);

  useEffect(() => {
    if (!IS_NATIVE) return;
    let cancelled = false;
    let removeListener: (() => void) | null = null;
    void import("@capacitor/app").then(async ({ App: CapacitorApp }) => {
      const handle = await CapacitorApp.addListener("backButton", () => {
        if (!closeTopOverlayRef.current()) void CapacitorApp.minimizeApp();
      });
      if (cancelled) void handle.remove();
      else removeListener = () => void handle.remove();
    });
    return () => {
      cancelled = true;
      removeListener?.();
    };
  }, []);

  const openMobileRail = (tab: RailTab) => {
    setRailTab(tab);
    setMobileRailOpen(true);
  };

  const railNode = (
    <WorkstationRail
      activeTab={railTab}
      onTabChange={setRailTab}
      starredCards={starredCards}
      graveyard={activeSession.graveyard}
      brief={activeSession.brief}
      sessionConstraints={activeSession.sessionConstraints ?? ""}
      tuning={tuning}
      isSynthesizing={isSynthesizing}
      onUpdateRatings={handleUpdateRatings}
      onToggleStar={handleToggleStar}
      onSynthesizeBrief={handleSynthesizeBrief}
      onCancelSynthesize={cancelActiveAiRequest}
      onClearBrief={() => updateActiveSession((s) => ({ ...s, brief: null }))}
      onCopyBrief={handleCopyBrief}
      onToggleGraveMute={handleToggleGraveMute}
      onReviveGraveEntry={handleReviveGraveEntry}
      onPurgeGraveEntry={handlePurgeGraveEntry}
      onUpdateSessionConstraints={(val) =>
        updateActiveSession((s) => ({ ...s, sessionConstraints: val }))
      }
      onUpdateTuning={handleUpdateTuning}
    />
  );

  return (
    <div
      className={`relative flex h-dvh w-full justify-center overflow-hidden ${
        uiPrefs.showGrid ? "px-grid-bg" : "bg-[var(--deck-void)]"
      }`}
    >
      {/* Wide Responsive Cyber-Deck Workstation Shell */}
      <div className="relative z-10 flex h-full w-full max-w-[1400px] flex-col lg:gap-[10px] lg:p-[10px]">
        {/* TOP HEADER BAR */}
        <header className="px-panel flex shrink-0 items-center justify-between gap-[8px] px-[10px] py-[7px] sm:gap-[12px] sm:px-[14px] sm:py-[8px]">
          <div className="flex min-w-0 flex-1 items-center gap-[8px] sm:gap-[12px]">
            <div className="flex shrink-0 items-center gap-[4px]">
              <button
                type="button"
                onClick={handleBrandClick}
                aria-label="NEURAL//DECK"
                className="cursor-pointer bg-transparent p-0 font-mono text-[12px] font-bold tracking-[0.08em] whitespace-nowrap text-[var(--deck-cyan)] select-none sm:text-[13px] sm:tracking-[0.1em]"
              >
                <span className="sm:hidden">N//D</span>
                <span className="hidden sm:inline">NEURAL//DECK</span>
              </button>
              {overclockActive && (
                <button
                  type="button"
                  onClick={coolDownOverclock}
                  title="Overclock Active — click to cool down"
                  aria-label="Overclock active, click to cool down"
                  className="flex h-[20px] w-[20px] cursor-pointer items-center justify-center border border-[var(--deck-amber)] bg-[var(--deck-amber-bg)] text-[var(--deck-amber)] hover:brightness-110"
                >
                  <PxBoltIcon size={11} color="var(--deck-amber)" />
                </button>
              )}
            </div>

            <span className="h-[16px] w-[1px] shrink-0 bg-[var(--deck-border)]" />

            {/* Session Switcher */}
            <button
              type="button"
              onClick={() => setSessionSwitcherOpen(true)}
              aria-label={`Switch session, current ${activeSession.title}`}
              className="flex min-w-0 flex-1 cursor-pointer items-center gap-[5px] px-[2px] py-[2px] text-left hover:brightness-110 sm:flex-initial"
            >
              <PxFolderIcon size={13} color="var(--deck-text)" className="shrink-0" />
              <span className="truncate font-mono text-[12px] font-bold text-[var(--deck-text)] sm:max-w-[260px] sm:text-[13px]">
                {activeSession.title} ▾
              </span>
            </button>
          </div>

          <div className="flex shrink-0 items-center gap-[5px] sm:gap-[6px]">
            {/* Mobile Rail Launchers (< lg) */}
            <button
              type="button"
              onClick={() => openMobileRail("shortlist")}
              aria-label={`Open shortlist (${starredCards.length} starred)`}
              className="px-chip-idle flex h-[30px] cursor-pointer items-center gap-[4px] px-[7px] font-mono text-[10px] font-bold whitespace-nowrap text-[var(--deck-cyan)] lg:hidden"
            >
              <PxTargetIcon size={11} color="var(--deck-cyan)" />
              <span>{starredCards.length}</span>
            </button>

            <button
              type="button"
              onClick={() => openMobileRail("graveyard")}
              aria-label={`Open graveyard (${activeSession.graveyard.length} banished)`}
              className="px-grave-badge flex h-[30px] cursor-pointer items-center gap-[4px] px-[7px] font-mono text-[10px] font-bold whitespace-nowrap text-[var(--deck-crimson)] lg:hidden"
            >
              <PxSkullIcon size={11} color="var(--deck-crimson)" />
              <span>{activeSession.graveyard.length}</span>
            </button>

            {/* Active Skill Cartridge Selector */}
            <button
              type="button"
              onClick={() =>
                setSkillsSheetState({ open: true, targetCard: null })
              }
              className="px-chip-idle hidden h-[32px] cursor-pointer items-center gap-[6px] px-[10px] font-mono text-[11px] font-bold whitespace-nowrap text-[var(--deck-magenta)] hover:brightness-110 sm:flex"
            >
              <PxChipIcon size={13} color="var(--deck-magenta)" />
              <span>Skill: {activeSkill?.badge ?? "10X_DIVERGE"}</span>
            </button>

            {/* Desktop Command Deck Shortcut Trigger */}
            <button
              type="button"
              onClick={() => setCommandPaletteOpen(true)}
              aria-label="Open Command Deck (Ctrl+K)"
              title="Command Deck (Ctrl+K / ⌘K)"
              className="px-chip-idle hidden h-[32px] cursor-pointer items-center gap-[5px] px-[9px] font-mono text-[11px] font-bold whitespace-nowrap text-[var(--deck-text-muted)] hover:text-[var(--deck-cyan)] lg:flex"
            >
              <PxCommandIcon size={12} color="var(--deck-cyan)" />
              <span>⌘K</span>
            </button>

            {/* Dedicated Options Button (AI Engine, Theme, Display, PWA, Backup) */}
            <button
              type="button"
              onClick={() => setOptionsOpen(true)}
              aria-label={
                activeProviderHasKey
                  ? "Open Deck Options"
                  : "Open Deck Options — API key needed"
              }
              title={
                activeProviderHasKey
                  ? "Deck Options"
                  : "Open Deck Options — API key needed"
              }
              className={`px-chip-idle relative flex h-[30px] cursor-pointer items-center gap-[5px] px-[8px] font-mono text-[11px] font-bold whitespace-nowrap text-[var(--deck-text)] hover:brightness-110 sm:h-[32px] sm:px-[10px] ${
                !activeProviderHasKey ? "border-[var(--deck-amber)]" : ""
              }`}
            >
              <PxSlidersIcon
                size={13}
                color={
                  activeProviderHasKey
                    ? "var(--deck-green)"
                    : "var(--deck-amber)"
                }
              />
              <span className="hidden sm:inline">Options</span>
              {!activeProviderHasKey && (
                <span
                  aria-hidden="true"
                  className="absolute -top-[3px] -right-[3px] h-[8px] w-[8px] border border-[var(--deck-panel)] bg-[var(--deck-amber)]"
                />
              )}
            </button>

            {/* Export Markdown Button */}
            <button
              type="button"
              onClick={() => setExportDialogOpen(true)}
              aria-label="Export session to Markdown"
              className="px-chip-idle flex h-[30px] cursor-pointer items-center gap-[5px] px-[8px] font-mono text-[11px] font-bold whitespace-nowrap text-[var(--deck-cyan)] hover:brightness-110 sm:h-[32px] sm:px-[10px]"
            >
              <PxExportIcon size={13} color="var(--deck-cyan)" />
              <span className="hidden sm:inline">Export</span>
            </button>
          </div>
        </header>

        {/* Dismissible In-App Browser Guidance Banner */}
        {!IS_NATIVE && inAppBrowserName && !inAppBannerDismissed && (
          <div
            role="status"
            className="flex shrink-0 items-center justify-between gap-[8px] border-x-2 border-b-2 border-[var(--deck-amber)] bg-[var(--deck-amber-bg)] px-[12px] py-[7px] lg:border-2"
          >
            <span className="min-w-0 flex-1 text-[12px] leading-[1.4] font-medium text-[var(--deck-text)]">
              {`Opened in ${inAppBrowserName} — tap ⋮ → Open in Chrome to install the app and keep your saved keys.`}
            </span>
            <button
              type="button"
              onClick={() => setInAppBannerDismissed(true)}
              aria-label="Dismiss in-app browser notice"
              className="px-chip-idle px-touch-ctrl h-[28px] shrink-0 cursor-pointer px-[9px] font-mono text-[10px] font-bold whitespace-nowrap text-[var(--deck-text)] hover:brightness-110"
            >
              Dismiss
            </button>
          </div>
        )}

        {/* WORKSTATION BODY: 2-Column Split on Desktop, Single Column on Mobile */}
        <div className="grid min-h-0 flex-1 grid-cols-1 lg:grid-cols-[minmax(0,1fr)_390px] lg:gap-[12px] xl:grid-cols-[minmax(0,1fr)_420px]">
          {/* LEFT / MAIN COLUMN: IDEA TREE WORKSPACE + SEED DOCK */}
          <div className="flex min-h-0 flex-col border-[var(--deck-border)] lg:border-2 lg:bg-[var(--deck-canvas)]">
            {/* Workspace Filter, Search & Human Authoring Toolbar */}
            <div className="shrink-0 border-b border-[var(--deck-border)] bg-[var(--deck-panel)] px-[10px] py-[6px]">
              <div className="flex flex-wrap items-center gap-[6px]">
                {/* Filter Tabs */}
                <div className="flex items-center gap-[4px]">
                  {(
                    [
                      { id: "ALL", label: `All (${activeSession.cards.length})` },
                      {
                        id: "STARRED",
                        label: `★ Starred (${starredCards.length})`,
                      },
                      { id: "ROOTS", label: "Roots" },
                    ] as const
                  ).map((tab) => {
                    const active = filterMode === tab.id;
                    return (
                      <button
                        key={tab.id}
                        type="button"
                        onClick={() => {
                          setFilterMode(tab.id);
                          if (tab.id === "ALL") setActiveTag(null);
                        }}
                        className={`px-touch-ctrl flex h-[28px] cursor-pointer items-center px-[9px] font-mono text-[11px] font-bold whitespace-nowrap hover:brightness-110 ${
                          active
                            ? "px-chip-active"
                            : "px-chip-idle text-[var(--deck-text-muted)]"
                        }`}
                      >
                        {tab.label}
                      </button>
                    );
                  })}
                </div>

                {/* Live Search Input */}
                <div className="relative min-w-[120px] flex-1">
                  <PxSearchIcon
                    size={12}
                    color="var(--deck-text-faint)"
                    className="pointer-events-none absolute top-1/2 left-[9px] -translate-y-1/2"
                  />
                  <input
                    ref={searchInputRef}
                    type="search"
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    aria-label="Search ideas or tags"
                    placeholder="Search ideas... (/)"
                    className="px-terminal-input h-[30px] w-full pr-[8px] pl-[28px] text-[12px]"
                  />
                </div>

                {/* Mobile Skill Trigger */}
                <button
                  type="button"
                  onClick={() =>
                    setSkillsSheetState({ open: true, targetCard: null })
                  }
                  className="px-chip-idle flex h-[30px] cursor-pointer items-center gap-[4px] px-[8px] font-mono text-[10px] font-bold whitespace-nowrap text-[var(--deck-magenta)] sm:hidden"
                >
                  <PxChipIcon size={11} color="var(--deck-magenta)" />
                  <span>{activeSkill?.badge ?? "SKILL"}</span>
                </button>

                {/* Manual Human Idea Authoring Trigger */}
                <button
                  type="button"
                  onClick={() =>
                    setManualComposerState({ open: true, parentCard: null })
                  }
                  className="px-btn-green flex h-[30px] shrink-0 cursor-pointer items-center gap-[5px] px-[10px] font-mono text-[11px] font-bold whitespace-nowrap hover:brightness-110"
                >
                  <PxPlusIcon size={11} color="var(--deck-green)" />
                  <span>Add Idea</span>
                </button>
              </div>

              {/* Active Tag Filter Strip */}
              {activeTag && (
                <div className="mt-[8px] flex items-center gap-[8px] font-mono text-[11px]">
                  <span className="text-[var(--deck-text-muted)]">
                    Filtered by tag:
                  </span>
                  <span className="font-bold text-[var(--deck-cyan)]">
                    #{activeTag}
                  </span>
                  <button
                    type="button"
                    onClick={() => setActiveTag(null)}
                    className="px-chip-idle cursor-pointer px-[7px] py-[2px] text-[10px] font-bold text-[var(--deck-text)]"
                  >
                    Clear Tag
                  </button>
                </div>
              )}
            </div>

            {/* Active AI Loading Banner */}
            {activeAiStatus && (
              <div
                role="status"
                aria-live="polite"
                className="flex shrink-0 items-center gap-[8px] border-b border-[var(--deck-cyan)]/30 bg-[var(--deck-cyan-soft)] px-[12px] py-[7px]"
              >
                <span className="h-[12px] w-[12px] shrink-0 animate-spin border-2 border-[var(--deck-cyan)] border-t-transparent" />
                <span className="min-w-0 flex-1 truncate font-mono text-[11px] font-bold text-[var(--deck-cyan)]">
                  {activeAiStatus}
                </span>
                <button
                  type="button"
                  onClick={cancelActiveAiRequest}
                  className="px-grave-badge px-touch-ctrl h-[26px] shrink-0 cursor-pointer px-[9px] font-mono text-[10px] font-bold whitespace-nowrap text-[var(--deck-crimson)] hover:brightness-110"
                >
                  Cancel
                </button>
              </div>
            )}

            {/* Multi-Select Splice Action Banner */}
            {selectedMashupIds.length > 0 && (
              <div className="flex shrink-0 items-center gap-[8px] border-b border-[var(--deck-magenta)]/40 bg-[var(--deck-magenta-soft)] px-[12px] py-[8px]">
                <PxSpliceIcon
                  size={16}
                  color="var(--deck-magenta)"
                  className="shrink-0"
                />
                <span className="flex-1 font-mono text-[11px] font-bold text-[var(--deck-text)]">
                  {selectedMashupIds.length}{" "}
                  {selectedMashupIds.length === 1
                    ? "idea armed (select 1 more to splice)"
                    : "ideas armed for splice"}
                </span>
                <button
                  type="button"
                  onClick={() => setSelectedMashupIds([])}
                  className="px-chip-idle flex h-[28px] cursor-pointer items-center px-[8px] font-mono text-[10px] font-bold text-[var(--deck-text-muted)] hover:text-[var(--deck-text)]"
                >
                  Clear
                </button>
                <button
                  type="button"
                  disabled={isAnyAiBusy || selectedMashupIds.length < 2}
                  onClick={executeMashup}
                  className="px-btn-magenta flex h-[28px] cursor-pointer items-center px-[10px] font-mono text-[10px] font-bold hover:brightness-110 disabled:opacity-50"
                >
                  Splice Ideas
                </button>
              </div>
            )}

            {/* Scrollable Idea Tree Canvas */}
            <main
              ref={treeScrollRef}
              className="relative min-h-0 flex-1 overflow-y-auto px-[12px] pt-[12px] pb-[18px]"
            >
              {visibleCards.length === 0 ? (
                <div className="flex h-full items-center justify-center p-[18px]">
                  <div className="px-cartridge flex w-full max-w-[440px] flex-col items-center p-[22px] text-center">
                    <PxSparkIcon
                      size={30}
                      color="var(--deck-cyan)"
                      className="mb-[10px]"
                    />
                    <div className="font-mono text-[13px] font-bold text-[var(--deck-cyan)]">
                      {activeSession.cards.length === 0
                        ? "Deck ready for a seed"
                        : "No matching ideas"}
                    </div>
                    <p className="mt-[8px] text-[13px] leading-[1.5] text-[var(--deck-text-muted)]">
                      {activeSession.cards.length === 0
                        ? "Type a concept below and click Spark Ideas, or click Add Idea above to write your own starting card."
                        : "Try clearing your search or tag filter to see all ideas in this session."}
                    </p>
                    {activeSession.cards.length > 0 && (
                      <button
                        type="button"
                        onClick={() => {
                          setFilterMode("ALL");
                          setSearchQuery("");
                          setActiveTag(null);
                        }}
                        className="px-chip-active mt-[12px] h-[32px] cursor-pointer px-[12px] font-mono text-[11px] font-bold"
                      >
                        Reset Filters
                      </button>
                    )}
                  </div>
                </div>
              ) : (
                <div className="flex flex-col">
                  {visibleCards.map((card) => (
                    <IdeaCardRow
                      key={card.id}
                      card={card}
                      subtreeCount={cardMeta.subtreeCounts.get(card.id) ?? 0}
                      parentTitle={
                        card.parentId
                          ? cardMeta.titleById.get(card.parentId) ?? null
                          : null
                      }
                      isFlatView={isFlatView}
                      compact={uiPrefs.compactCards}
                      activeSkill={activeSkill}
                      allSkills={allSkills}
                      activeTag={activeTag}
                      isSelected={selectedMashupSet.has(card.id)}
                      isKeyboardFocused={focusedCardId === card.id}
                      isBusy={isAnyAiBusy}
                      onQuickBranch={(c) => {
                        if (activeSkill) branchCardWithSkill(c, activeSkill);
                      }}
                      onSteeredBranch={(c, sk, note) =>
                        branchCardWithSkill(c, sk, note)
                      }
                      onPickSkillBranch={(c) =>
                        setSkillsSheetState({ open: true, targetCard: c })
                      }
                      onAddManualChild={(c) =>
                        setManualComposerState({ open: true, parentCard: c })
                      }
                      onSaveEdit={handleSaveCardEdit}
                      onToggleCollapse={handleToggleCollapse}
                      onToggleStar={handleToggleStar}
                      onToggleSelectMashup={handleToggleSelectMashup}
                      onClickTag={handleClickTag}
                      onCopyCard={handleCopyCard}
                      onBanishCard={(c) => setBanishTarget(c)}
                    />
                  ))}
                </div>
              )}
            </main>

            {/* Storage quota warning banner */}
            {storageFull && (
              <div
                role="alert"
                className="flex shrink-0 items-center gap-[8px] border-t border-[var(--deck-amber)]/60 bg-[var(--deck-amber-bg)] px-[12px] py-[7px]"
              >
                <span className="flex-1 text-[12px] font-medium text-[var(--deck-text)]">
                  Local storage is full — new edits stay in memory until freed.
                </span>
                <button
                  type="button"
                  onClick={() => void handleExportBackupJson()}
                  className="px-chip-active h-[30px] shrink-0 cursor-pointer px-[10px] font-mono text-[11px] font-bold whitespace-nowrap"
                >
                  Backup JSON
                </button>
              </div>
            )}

            {/* Prompt for an API key before the first AI call */}
            {!activeProviderHasKey && (
              <div
                role="status"
                className="flex shrink-0 items-center gap-[8px] border-t border-[var(--deck-amber)]/40 bg-[var(--deck-panel-alt)] px-[12px] py-[8px]"
              >
                <span className="flex-1 text-[12px] leading-[1.4] text-[var(--deck-text)]">
                  {tuning.provider === "openrouter"
                    ? "Add your OpenRouter API key to start sparking ideas."
                    : "Add your Gemini API key to start sparking ideas."}
                </span>
                <button
                  type="button"
                  onClick={() => setOptionsOpen(true)}
                  className="px-chip-active h-[32px] shrink-0 cursor-pointer px-[10px] font-mono text-[11px] font-bold whitespace-nowrap"
                >
                  Add Key
                </button>
              </div>
            )}

            {/* BOTTOM SEED DOCK */}
            <footer className="shrink-0 border-t-2 border-[var(--deck-border)] bg-[var(--deck-panel)] px-[12px] pt-0 pb-[8px]">
              {/* Top Drag Handle — pull up for longer multi-paragraph prompts, double-click to reset */}
              <div
                role="separator"
                tabIndex={0}
                aria-orientation="horizontal"
                aria-label="Drag to resize prompt field"
                aria-valuenow={seedBoxHeight}
                aria-valuemin={MIN_SEED_HEIGHT}
                aria-valuemax={360}
                title="Drag up or down to resize prompt (double-click to reset)"
                onPointerDown={(e) => {
                  e.preventDefault();
                  e.currentTarget.setPointerCapture(e.pointerId);
                  seedDragRef.current = {
                    startY: e.clientY,
                    startHeight: seedBoxHeight,
                  };
                }}
                onPointerMove={(e) => {
                  if (!seedDragRef.current) return;
                  const delta = seedDragRef.current.startY - e.clientY;
                  setSeedBoxHeight(
                    clampSeedHeight(seedDragRef.current.startHeight + delta)
                  );
                }}
                onPointerUp={(e) => {
                  if (seedDragRef.current) {
                    if (e.currentTarget.hasPointerCapture(e.pointerId)) {
                      e.currentTarget.releasePointerCapture(e.pointerId);
                    }
                    seedDragRef.current = null;
                  }
                }}
                onPointerCancel={() => {
                  seedDragRef.current = null;
                }}
                onDoubleClick={() => setSeedBoxHeight(DEFAULT_SEED_HEIGHT)}
                onKeyDown={(e) => {
                  if (e.key === "ArrowUp") {
                    e.preventDefault();
                    setSeedBoxHeight((h) => clampSeedHeight(h + 24));
                  } else if (e.key === "ArrowDown") {
                    e.preventDefault();
                    setSeedBoxHeight((h) => clampSeedHeight(h - 24));
                  } else if (e.key === "Home") {
                    e.preventDefault();
                    setSeedBoxHeight(DEFAULT_SEED_HEIGHT);
                  }
                }}
                className="group -mx-[12px] flex h-[16px] cursor-ns-resize touch-none items-center justify-center select-none focus:outline-none focus-visible:bg-[var(--deck-cyan-soft)]"
              >
                <span className="flex items-center gap-[3px]" aria-hidden="true">
                  <span className="h-[2px] w-[14px] bg-[var(--deck-border-strong)] transition-colors group-hover:bg-[var(--deck-cyan)] group-focus-visible:bg-[var(--deck-cyan)]" />
                  <span className="h-[2px] w-[4px] bg-[var(--deck-text-faint)] transition-colors group-hover:bg-[var(--deck-cyan)] group-focus-visible:bg-[var(--deck-cyan)]" />
                  <span className="h-[2px] w-[14px] bg-[var(--deck-border-strong)] transition-colors group-hover:bg-[var(--deck-cyan)] group-focus-visible:bg-[var(--deck-cyan)]" />
                </span>
              </div>

              <textarea
                ref={seedTextareaRef}
                value={seedPromptInput}
                onChange={(e) => {
                  setSeedPromptInput(e.target.value);
                  if (previousSeedDraft !== null) setPreviousSeedDraft(null);
                }}
                onBlur={() => {
                  if (seedPromptInput !== activeSession.seedPrompt) {
                    updateActiveSession((s) => ({
                      ...s,
                      seedPrompt: seedPromptInput,
                    }));
                  }
                }}
                onKeyDown={(e) => {
                  if ((e.metaKey || e.ctrlKey) && e.key === "Enter") {
                    e.preventDefault();
                    if (!isAnyAiBusy) sparkRootIdeas();
                  }
                }}
                rows={3}
                aria-label="Brainstorm seed prompt"
                placeholder='Enter a raw idea, problem, or "what-if" seed... (Ctrl+Enter to spark)'
                className="px-terminal-input block h-[var(--seed-height,88px)] w-full resize-none overflow-y-auto p-[8px] text-[13px] leading-[1.45]"
              />

              <div className="mt-[6px] flex items-center gap-[8px]">
                {/* 1-Click Inline Seed Sharpener */}
                <button
                  type="button"
                  disabled={isAnyAiBusy}
                  onClick={handleSharpenSeed}
                  className="px-btn-magenta px-touch-ctrl flex h-[34px] cursor-pointer items-center justify-center gap-[6px] px-[12px] font-mono text-[11px] font-bold whitespace-nowrap hover:brightness-110 disabled:opacity-50"
                >
                  <PxSparkIcon size={13} color="var(--deck-magenta)" />
                  <span>{isSharpening ? "Sharpening..." : "Sharpen Seed"}</span>
                </button>

                {/* Feature-detected Voice-to-Seed Dictation */}
                {speechSupported && (
                  <button
                    type="button"
                    onClick={handleToggleVoiceDictation}
                    aria-label={
                      isDictating ? "Stop voice dictation" : "Dictate seed idea"
                    }
                    aria-pressed={isDictating}
                    title={
                      isDictating
                        ? "Listening — click to stop"
                        : "Voice-to-Seed dictation"
                    }
                    className={`px-touch-ctrl flex h-[34px] shrink-0 cursor-pointer items-center justify-center gap-[5px] px-[10px] font-mono text-[11px] font-bold whitespace-nowrap hover:brightness-110 ${
                      isDictating
                        ? "px-grave-badge animate-pulse text-[var(--deck-crimson)]"
                        : "px-chip-idle text-[var(--deck-text-muted)] hover:text-[var(--deck-cyan)]"
                    }`}
                  >
                    <PxMicIcon
                      size={13}
                      color={
                        isDictating
                          ? "var(--deck-crimson)"
                          : "var(--deck-cyan)"
                      }
                    />
                    <span className="hidden sm:inline">
                      {isDictating ? "Listening" : "Voice"}
                    </span>
                  </button>
                )}

                {previousSeedDraft !== null && (
                  <button
                    type="button"
                    onClick={() => {
                      setSeedPromptInput(previousSeedDraft);
                      updateActiveSession((s) => ({
                        ...s,
                        seedPrompt: previousSeedDraft,
                      }));
                      setPreviousSeedDraft(null);
                    }}
                    className="px-chip-idle px-touch-ctrl flex h-[34px] cursor-pointer items-center px-[10px] font-mono text-[10px] font-bold whitespace-nowrap text-[var(--deck-text-muted)] hover:text-[var(--deck-text)]"
                  >
                    Revert
                  </button>
                )}

                <div className="hidden flex-1 truncate text-right font-mono text-[10px] text-[var(--deck-text-faint)] sm:block">
                  {formatActiveEngineLabel(tuning, providerKeys)}
                </div>

                {/* Primary CTA: Spark Ideas */}
                <button
                  type="button"
                  disabled={isAnyAiBusy}
                  onClick={() => sparkRootIdeas()}
                  className="px-btn-cyan px-touch-ctrl flex h-[34px] flex-1 cursor-pointer items-center justify-center gap-[6px] px-[14px] font-mono text-[12px] font-bold whitespace-nowrap hover:brightness-110 disabled:opacity-50 sm:flex-initial"
                >
                  <PxBranchIcon size={14} color="var(--deck-cyan-btn-text)" />
                  <span>Spark Ideas</span>
                </button>
              </div>
            </footer>
          </div>

          {/* RIGHT COLUMN: PERSISTENT DESKTOP WORKSTATION RAIL */}
          <div className="hidden min-h-0 lg:flex lg:flex-col">{railNode}</div>
        </div>
      </div>

      {/* Brief Pixel Spark Flash on Overclock Engage */}
      {overclockBurst && (
        <div
          aria-hidden="true"
          className="px-overclock-burst fixed inset-0 z-50"
        />
      )}

      {/* Toast Notification with Interactive Undo / Custom Action */}
      {toast && (
        <div
          role="status"
          aria-live="polite"
          className="px-cartridge fixed top-[66px] left-1/2 z-50 flex max-w-[92vw] -translate-x-1/2 items-center gap-[10px] border-[var(--deck-cyan)] px-[14px] py-[8px] font-mono text-[11px] font-bold text-[var(--deck-text)]"
        >
          <span className="truncate">{toast.message}</span>
          {toast.canUndo && (
            <button
              type="button"
              onClick={handleUndo}
              className="shrink-0 cursor-pointer bg-[var(--deck-cyan-btn-bg)] px-[8px] py-[3px] font-mono text-[10px] font-bold text-[var(--deck-cyan-btn-text)]"
            >
              Undo
            </button>
          )}
          {toast.actionLabel && toast.onAction && (
            <button
              type="button"
              onClick={toast.onAction}
              className="shrink-0 cursor-pointer border border-[var(--deck-amber)] bg-[var(--deck-amber-bg)] px-[8px] py-[3px] font-mono text-[10px] font-bold text-[var(--deck-amber)]"
            >
              {toast.actionLabel}
            </button>
          )}
        </div>
      )}

      {/* MOBILE DRAWER FOR WORKSTATION RAIL */}
      <BottomSheetShell
        open={mobileRailOpen}
        onClose={() => setMobileRailOpen(false)}
      >
        <div className="mb-[8px] flex items-center justify-between">
          <span className="font-mono text-[11px] font-bold text-[var(--deck-text-muted)]">
            Workstation Panel
          </span>
          <button
            type="button"
            onClick={() => setMobileRailOpen(false)}
            className="px-chip-idle cursor-pointer px-[10px] py-[4px] font-mono text-[10px] font-bold text-[var(--deck-text)]"
          >
            Done
          </button>
        </div>
        <div className="h-[68vh] min-h-[380px]">{railNode}</div>
      </BottomSheetShell>

      {/* Offline Connectivity Indicator */}
      <OfflineIndicator />

      {/* OPTIONS MODAL */}
      <OptionsDialog
        open={optionsOpen}
        onClose={() => setOptionsOpen(false)}
        prefs={uiPrefs}
        tuning={tuning}
        providerKeys={providerKeys}
        keySaveFailed={keySaveFailed}
        inAppBrowserName={inAppBrowserName}
        buildLabel={buildLabel}
        onUpdateProviderKeys={handleUpdateProviderKeys}
        openRouterModels={openRouterModels}
        featuredModels={featuredModels}
        onUpdatePrefs={handleUpdatePrefs}
        onUpdateTuning={handleUpdateTuning}
        onExportBackupJson={() => void handleExportBackupJson()}
        onImportBackupJson={handleImportBackupJson}
        onCopyDiagnostics={handleCopyDiagnostics}
      />

      {/* COMMAND DECK PALETTE (Ctrl/Cmd+K) */}
      <CommandPaletteDialog
        open={commandPaletteOpen}
        onClose={() => setCommandPaletteOpen(false)}
        sessions={sessions}
        activeSessionId={activeSession.id}
        skills={allSkills}
        activeSkillId={activeSkill?.id ?? ""}
        cards={activeSession.cards}
        theme={uiPrefs.theme}
        overclockActive={overclockActive}
        onSelectSession={handleSelectSession}
        onCreateSession={() => setCreateSessionOpen(true)}
        onSelectSkill={(skill) => handleSelectSkill(skill, null)}
        onJumpToCard={handleJumpToCard}
        onOpenManualIdea={() =>
          setManualComposerState({ open: true, parentCard: null })
        }
        onOpenOptions={() => setOptionsOpen(true)}
        onOpenExportMarkdown={() => setExportDialogOpen(true)}
        onDownloadBackup={() => void handleExportBackupJson()}
        onToggleTheme={() =>
          handleUpdatePrefs({
            ...uiPrefs,
            theme: uiPrefs.theme === "dark" ? "light" : "dark",
          })
        }
        onToggleOverclock={handleToggleOverclock}
      />

      {/* SKILLS SHEET */}
      <SkillsSheet
        open={skillsSheetState.open}
        onClose={() => setSkillsSheetState({ open: false, targetCard: null })}
        skills={allSkills}
        activeSkill={activeSkill}
        targetCard={skillsSheetState.targetCard}
        onSelectSkill={handleSelectSkill}
        onDeleteCustomSkill={handleDeleteCustomSkill}
        onOpenForgeDialog={() => setForgeSkillOpen(true)}
      />

      {/* MODAL DIALOGS */}
      <ManualCardDialog
        open={manualComposerState.open}
        parentCard={manualComposerState.parentCard}
        onClose={() => setManualComposerState({ open: false, parentCard: null })}
        onCreate={handleCreateManualCard}
      />

      <SessionSwitcherDialog
        open={sessionSwitcherOpen}
        sessions={sessions}
        activeSessionId={activeSession.id}
        onClose={() => setSessionSwitcherOpen(false)}
        onSelectSession={handleSelectSession}
        onCreateNew={() => setCreateSessionOpen(true)}
        onRenameCurrent={() => setRenameSessionOpen(true)}
        onDeleteCurrent={handleDeleteCurrentSession}
      />

      <TextPromptDialog
        open={createSessionOpen}
        title="New Brainstorm Session"
        placeholder="Session codename (e.g. NEXT_GEN_SYNTH)"
        initialValue=""
        confirmLabel="Create"
        onClose={() => setCreateSessionOpen(false)}
        onConfirm={handleCreateSession}
      />

      <TextPromptDialog
        open={renameSessionOpen}
        title="Rename Session"
        placeholder="Session codename"
        initialValue={activeSession.title}
        confirmLabel="Save"
        onClose={() => setRenameSessionOpen(false)}
        onConfirm={handleRenameSession}
      />

      <BanishDialog
        card={banishTarget}
        subtreeCount={
          banishTarget ? (cardMeta.subtreeCounts.get(banishTarget.id) ?? 0) : 0
        }
        onClose={() => setBanishTarget(null)}
        onBanish={handleBanishConfirm}
      />

      <ForgeSkillDialog
        open={forgeSkillOpen}
        onClose={() => setForgeSkillOpen(false)}
        onForge={handleForgeCustomSkill}
        onToast={(m) => showToast(m)}
      />

      <ErrorDialog
        error={errorDialog}
        onClose={() => setErrorDialog(null)}
      />

      <ExportMarkdownDialog
        open={exportDialogOpen}
        sessionTitle={activeSession.title}
        markdown={exportedMarkdown}
        onClose={() => setExportDialogOpen(false)}
        onCopy={async () => {
          try {
            await copyText(exportedMarkdown);
            showToast("Copied Markdown to clipboard.");
          } catch {
            showToast("Clipboard unavailable.");
          }
        }}
        onDownload={handleDownloadMarkdown}
      />
    </div>
  );
}
