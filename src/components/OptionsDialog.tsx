import React, { useEffect, useId, useMemo, useRef, useState } from "react";
import type {
  AiProvider,
  DeckTuningConfig,
  OpenRouterModelInfo,
  ProviderKeys,
  ThemeMode,
  UiPreferences,
} from "../types/deck";
import {
  type BackupImportMode,
  type ParsedBackupPayload,
  summarizeBackup,
  validateAndParseBackup,
} from "../utils/backupUtils";
import { IS_NATIVE } from "../platform/native";
import { getGeminiPresetInfo, getKeyPrefixWarning } from "../ai/modelConfig";
import { isMobileChromium, isStandaloneDisplayMode } from "../utils/browserEnv";
import { NativeDialog } from "./NativeDialog";
import { PxImportIcon, PxSlidersIcon } from "./PixelIcons";

interface OptionsDialogProps {
  open: boolean;
  onClose: () => void;
  prefs: UiPreferences;
  tuning: DeckTuningConfig;
  providerKeys: ProviderKeys;
  keySaveFailed: boolean;
  inAppBrowserName: string | null;
  buildLabel: string;
  onUpdateProviderKeys: (next: ProviderKeys) => void;
  openRouterModels: OpenRouterModelInfo[];
  featuredModels: OpenRouterModelInfo[];
  onUpdatePrefs: (next: UiPreferences) => void;
  onUpdateTuning: (next: DeckTuningConfig) => void;
  onExportBackupJson: () => void;
  onImportBackupJson: (
    payload: ParsedBackupPayload,
    mode: BackupImportMode
  ) => void;
  onCopyDiagnostics: () => Promise<boolean>;
}

const THEMES: Array<{ id: ThemeMode; label: string; desc: string }> = [
  { id: "dark", label: "Dark Mode", desc: "Midnight cyber-deck" },
  { id: "light", label: "Light Mode", desc: "Daylight blueprint" },
];

const DIRECT_PROVIDERS: Array<{ id: AiProvider; label: string; desc: string }> = [
  { id: "gemini", label: "Gemini", desc: "Your Google AI Studio key" },
  { id: "openrouter", label: "OpenRouter", desc: "Your key, any model" },
];

interface ApiKeyFieldProps {
  id: string;
  provider: AiProvider;
  label: string;
  value: string;
  saveFailed: boolean;
  placeholder: string;
  getKeyUrl: string;
  getKeyLabel: string;
  onChange: (next: string) => void;
}

/** Masked API key input. Keys live in local device storage and are never included in backups. */
const ApiKeyField: React.FC<ApiKeyFieldProps> = ({
  id,
  provider,
  label,
  value,
  saveFailed,
  placeholder,
  getKeyUrl,
  getKeyLabel,
  onChange,
}) => {
  const [reveal, setReveal] = useState(false);
  const prefixWarning = getKeyPrefixWarning(provider, value);
  return (
    <div className="space-y-[6px]">
      <div className="flex items-center justify-between gap-[8px]">
        <label
          htmlFor={id}
          className="font-mono text-[11px] font-bold text-[var(--deck-text)]"
        >
          {label}
        </label>
        <span
          className={`font-mono text-[10px] font-bold ${
            saveFailed
              ? "text-[var(--deck-crimson)]"
              : value
              ? "text-[var(--deck-green)]"
              : "text-[var(--deck-amber)]"
          }`}
        >
          {saveFailed
            ? "Save failed (storage full)"
            : value
            ? "Key saved"
            : "No key"}
        </span>
      </div>
      <div className="flex gap-[6px]">
        <input
          id={id}
          type={reveal ? "text" : "password"}
          value={value}
          onChange={(e) => onChange(e.target.value.trim())}
          placeholder={placeholder}
          autoComplete="off"
          autoCapitalize="off"
          autoCorrect="off"
          spellCheck={false}
          className="px-terminal-input h-[36px] min-w-0 flex-1 px-[10px] font-mono text-[12px]"
        />
        <button
          type="button"
          onClick={() => setReveal((r) => !r)}
          aria-label={reveal ? `Hide ${label}` : `Show ${label}`}
          className="px-chip-idle h-[36px] shrink-0 cursor-pointer px-[10px] font-mono text-[11px] font-bold text-[var(--deck-text-muted)]"
        >
          {reveal ? "Hide" : "Show"}
        </button>
        {value && (
          <button
            type="button"
            onClick={() => onChange("")}
            className="px-grave-badge text-[var(--deck-crimson)] h-[36px] shrink-0 cursor-pointer px-[10px] font-mono text-[11px] font-bold"
          >
            Clear
          </button>
        )}
      </div>
      {prefixWarning && (
        <div
          role="alert"
          className="border border-[var(--deck-amber)] bg-[var(--deck-amber-bg)] px-[9px] py-[6px] text-[11px] leading-[1.4] text-[var(--deck-amber)]"
        >
          {prefixWarning}
        </div>
      )}
      <div className="text-[11px] leading-[1.4] text-[var(--deck-text-muted)]">
        {IS_NATIVE
          ? "Saved in this app's storage on your phone (never in backups) and sent only to the provider."
          : "Saved in this browser on this device (never in backups) and sent only to the provider. Avoid saving keys on shared computers, and consider setting a spend limit on your key."}{" "}
        <a
          href={getKeyUrl}
          target="_blank"
          rel="noreferrer noopener"
          className="font-bold text-[var(--deck-cyan)] underline"
        >
          {getKeyLabel}
        </a>
      </div>
    </div>
  );
};

export const OptionsDialog: React.FC<OptionsDialogProps> = ({
  open,
  onClose,
  prefs,
  tuning,
  providerKeys,
  keySaveFailed,
  inAppBrowserName,
  buildLabel,
  onUpdateProviderKeys,
  openRouterModels,
  featuredModels,
  onUpdatePrefs,
  onUpdateTuning,
  onExportBackupJson,
  onImportBackupJson,
  onCopyDiagnostics,
}) => {
  const isStandalone = isStandaloneDisplayMode();
  const mobileChromium =
    typeof navigator !== "undefined"
      ? isMobileChromium(navigator.userAgent)
      : false;
  const [modelSearch, setModelSearch] = useState("");
  const [pendingBackup, setPendingBackup] = useState<ParsedBackupPayload | null>(
    null
  );
  const [backupFileName, setBackupFileName] = useState<string>("");
  const [backupError, setBackupError] = useState<string | null>(null);
  const [diagnosticsCopied, setDiagnosticsCopied] = useState(false);
  const diagnosticsTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const titleId = useId();
  const modelSelectId = useId();

  useEffect(() => {
    return () => {
      if (diagnosticsTimerRef.current !== null) {
        clearTimeout(diagnosticsTimerRef.current);
      }
    };
  }, []);

  const handleCopyDiagnosticsClick = async () => {
    const copied = await onCopyDiagnostics();
    if (!copied) return;
    setDiagnosticsCopied(true);
    if (diagnosticsTimerRef.current !== null) {
      clearTimeout(diagnosticsTimerRef.current);
    }
    diagnosticsTimerRef.current = setTimeout(() => {
      setDiagnosticsCopied(false);
      diagnosticsTimerRef.current = null;
    }, 2000);
  };

  const pendingSummary = useMemo(
    () => (pendingBackup ? summarizeBackup(pendingBackup) : null),
    [pendingBackup]
  );

  const handleSelectBackupFile = async (
    e: React.ChangeEvent<HTMLInputElement>
  ) => {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    setBackupError(null);
    try {
      const text = await file.text();
      const parsed = validateAndParseBackup(text);
      setPendingBackup(parsed);
      setBackupFileName(file.name);
    } catch (err) {
      setPendingBackup(null);
      setBackupFileName("");
      setBackupError(
        err instanceof Error ? err.message : "Could not read backup JSON."
      );
    }
  };

  const handleConfirmImport = (mode: BackupImportMode) => {
    if (!pendingBackup) return;
    onImportBackupJson(pendingBackup, mode);
    setPendingBackup(null);
    setBackupFileName("");
    setBackupError(null);
  };

  const filteredModels = useMemo(() => {
    const q = modelSearch.trim().toLowerCase();
    const source = openRouterModels.length > 0 ? openRouterModels : featuredModels;
    if (!q) return source;
    return source.filter(
      (m) =>
        m.id.toLowerCase().includes(q) || m.name.toLowerCase().includes(q)
    );
  }, [modelSearch, openRouterModels, featuredModels]);

  return (
    <NativeDialog
      open={open}
      onClose={onClose}
      variant="modal"
      maxWidthClass="max-w-[540px]"
      ariaLabelledBy={titleId}
    >
      {/* Header */}
      <div className="flex items-center justify-between gap-[8px] border-b border-[var(--deck-border)] pb-[10px]">
        <div className="flex items-center gap-[8px]">
          <PxSlidersIcon size={16} color="var(--deck-cyan)" />
          <h2
            id={titleId}
            className="font-mono text-[14px] font-bold tracking-[0.04em] text-[var(--deck-cyan)]"
          >
            Options
          </h2>
        </div>
        <button
          type="button"
          onClick={onClose}
          className="px-chip-idle px-touch-ctrl h-[28px] cursor-pointer px-[10px] font-mono text-[11px] font-bold text-[var(--deck-text-muted)] hover:text-[var(--deck-text)]"
        >
          Done
        </button>
      </div>

        <div className="mt-[14px] space-y-[18px]">
          {/* AI Engine & BYOK Model Selection */}
          <div className="space-y-[10px]">
            <div className="flex items-center justify-between gap-[8px]">
              <div className="font-mono text-[11px] font-bold text-[var(--deck-text)]">
                AI Engine &amp; Model Selection
              </div>
            </div>

            <div className="grid grid-cols-2 gap-[8px]">
              {DIRECT_PROVIDERS.map((p) => {
                const active = tuning.provider === p.id;
                return (
                  <button
                    key={p.id}
                    type="button"
                    aria-pressed={active}
                    onClick={() =>
                      onUpdateTuning({ ...tuning, provider: p.id })
                    }
                    className={`cursor-pointer p-[10px] text-left ${
                      active
                        ? "px-chip-active"
                        : "px-chip-idle text-[var(--deck-text-muted)] hover:text-[var(--deck-text)]"
                    }`}
                  >
                    <div className="font-mono text-[12px] font-bold">
                      {p.label}
                    </div>
                    <div className="mt-[2px] text-[11px] opacity-80">
                      {p.desc}
                    </div>
                  </button>
                );
              })}
            </div>

            {tuning.provider === "openrouter" ? (
              <div className="space-y-[10px] border border-[var(--deck-border)] bg-[var(--deck-panel-alt)] p-[12px]">
                <ApiKeyField
                  id="openrouter-api-key"
                  provider="openrouter"
                  label="OpenRouter API Key"
                  value={providerKeys.openRouterApiKey}
                  saveFailed={keySaveFailed}
                  placeholder="sk-or-v1-..."
                  getKeyUrl="https://openrouter.ai/keys"
                  getKeyLabel="Get a key at openrouter.ai/keys"
                  onChange={(next) =>
                    onUpdateProviderKeys({ ...providerKeys, openRouterApiKey: next })
                  }
                />

                {/* Quick-Pick Models */}
                <div className="border-t border-[var(--deck-border)] pt-[10px]">
                  <div className="mb-[6px] font-mono text-[10px] font-bold text-[var(--deck-text-muted)]">
                    Popular Models
                  </div>
                  <div className="grid grid-cols-2 gap-[6px]">
                    {featuredModels.map((m) => {
                      const active = tuning.openRouterModel === m.id;
                      return (
                        <button
                          key={m.id}
                          type="button"
                          onClick={() =>
                            onUpdateTuning({ ...tuning, openRouterModel: m.id })
                          }
                          className={`flex cursor-pointer items-center justify-between gap-[6px] px-[8px] py-[6px] text-left font-mono text-[10px] font-bold ${
                            active
                              ? "px-chip-active"
                              : "px-chip-idle text-[var(--deck-text-muted)] hover:text-[var(--deck-text)]"
                          }`}
                          title={m.id}
                        >
                          <span className="min-w-0 truncate">{m.name}</span>
                          {m.isFree && (
                            <span className="shrink-0 border border-[var(--deck-green)] bg-[var(--deck-green-bg)] px-[4px] py-[1px] font-mono text-[9px] font-bold text-[var(--deck-green)]">
                              FREE
                            </span>
                          )}
                        </button>
                      );
                    })}
                  </div>
                </div>

                {/* Full OpenRouter Catalog Picker */}
                <div className="space-y-[6px]">
                  <label
                    htmlFor={modelSelectId}
                    className="block font-mono text-[10px] font-bold text-[var(--deck-text-muted)]"
                  >
                    Model Catalog ({filteredModels.length} available)
                  </label>
                  <input
                    type="search"
                    value={modelSearch}
                    onChange={(e) => setModelSearch(e.target.value)}
                    placeholder="Filter models (e.g. claude, gpt, deepseek, llama)..."
                    aria-label="Filter OpenRouter models"
                    className="px-terminal-input h-[32px] w-full px-[10px] text-[12px]"
                  />
                  <select
                    id={modelSelectId}
                    value={tuning.openRouterModel}
                    onChange={(e) =>
                      onUpdateTuning({
                        ...tuning,
                        openRouterModel: e.target.value,
                      })
                    }
                    className="px-terminal-input h-[34px] w-full px-[8px] font-mono text-[11px]"
                  >
                    {!filteredModels.some(
                      (m) => m.id === tuning.openRouterModel
                    ) && (
                      <option value={tuning.openRouterModel}>
                        {tuning.openRouterModel}
                      </option>
                    )}
                    {filteredModels.map((m) => (
                      <option key={m.id} value={m.id}>
                        {m.name} ({m.id})
                      </option>
                    ))}
                  </select>
                </div>
              </div>
            ) : (
              <div className="space-y-[8px] border border-[var(--deck-border)] bg-[var(--deck-panel-alt)] p-[12px]">
                <ApiKeyField
                  id="gemini-api-key"
                  provider="gemini"
                  label="Gemini API Key"
                  value={providerKeys.geminiApiKey}
                  saveFailed={keySaveFailed}
                  placeholder="AIza..."
                  getKeyUrl="https://aistudio.google.com/apikey"
                  getKeyLabel="Get a free key at aistudio.google.com/apikey"
                  onChange={(next) =>
                    onUpdateProviderKeys({ ...providerKeys, geminiApiKey: next })
                  }
                />
                <div className="text-[11px] leading-[1.45] text-[var(--deck-text-muted)]">
                  Uses{" "}
                  <strong className="text-[var(--deck-text)]">
                    {getGeminiPresetInfo("balanced").label}
                  </strong>{" "}
                  (or{" "}
                  <strong className="text-[var(--deck-text)]">
                    {getGeminiPresetInfo("fast").label}
                  </strong>{" "}
                  in Fast mode). Switch to{" "}
                  <strong className="text-[var(--deck-text)]">OpenRouter</strong>{" "}
                  to use Claude, GPT, DeepSeek, or Llama with your own OpenRouter
                  key.
                </div>
              </div>
            )}
          </div>

          {/* Appearance / Theme */}
          <div className="border-t border-[var(--deck-border)] pt-[14px]">
            <div className="font-mono text-[11px] font-bold text-[var(--deck-text)]">
              Appearance
            </div>
            <div className="mt-[6px] grid grid-cols-2 gap-[8px]">
              {THEMES.map((t) => {
                const active = prefs.theme === t.id;
                return (
                  <button
                    key={t.id}
                    type="button"
                    aria-pressed={active}
                    onClick={() => onUpdatePrefs({ ...prefs, theme: t.id })}
                    className={`cursor-pointer p-[10px] text-left ${
                      active
                        ? "px-chip-active"
                        : "px-chip-idle text-[var(--deck-text-muted)] hover:text-[var(--deck-text)]"
                    }`}
                  >
                    <div className="font-mono text-[12px] font-bold">
                      {t.label}
                    </div>
                    <div className="mt-[2px] text-[11px] opacity-80">
                      {t.desc}
                    </div>
                  </button>
                );
              })}
            </div>
          </div>

          {/* Workspace Display Toggles */}
          <div className="space-y-[8px]">
            <div className="font-mono text-[11px] font-bold text-[var(--deck-text)]">
              Workspace Display
            </div>

            <div className="flex items-center justify-between border border-[var(--deck-border)] bg-[var(--deck-panel-alt)] px-[12px] py-[9px]">
              <div>
                <div className="font-mono text-[12px] font-bold text-[var(--deck-text)]">
                  Dot-Grid Backdrop
                </div>
                <div className="text-[11px] text-[var(--deck-text-muted)]">
                  Show pixel drafting grid behind panels
                </div>
              </div>
              <button
                type="button"
                role="switch"
                aria-label="Toggle Dot-Grid Backdrop"
                aria-checked={prefs.showGrid}
                onClick={() =>
                  onUpdatePrefs({ ...prefs, showGrid: !prefs.showGrid })
                }
                className={`h-[28px] min-w-[60px] cursor-pointer px-[10px] font-mono text-[11px] font-bold ${
                  prefs.showGrid
                    ? "px-chip-active"
                    : "px-chip-idle text-[var(--deck-text-muted)]"
                }`}
              >
                {prefs.showGrid ? "On" : "Off"}
              </button>
            </div>

            <div className="flex items-center justify-between border border-[var(--deck-border)] bg-[var(--deck-panel-alt)] px-[12px] py-[9px]">
              <div>
                <div className="font-mono text-[12px] font-bold text-[var(--deck-text)]">
                  Compact Idea Cards
                </div>
                <div className="text-[11px] text-[var(--deck-text-muted)]">
                  Tighter card spacing for larger idea trees
                </div>
              </div>
              <button
                type="button"
                role="switch"
                aria-label="Toggle Compact Idea Cards"
                aria-checked={prefs.compactCards}
                onClick={() =>
                  onUpdatePrefs({ ...prefs, compactCards: !prefs.compactCards })
                }
                className={`h-[28px] min-w-[60px] cursor-pointer px-[10px] font-mono text-[11px] font-bold ${
                  prefs.compactCards
                    ? "px-chip-active"
                    : "px-chip-idle text-[var(--deck-text-muted)]"
                }`}
              >
                {prefs.compactCards ? "On" : "Off"}
              </button>
            </div>
          </div>

          {/* Install App (PWA) — web only, hidden inside native APK */}
          {!IS_NATIVE && (
            <div className="border-t border-[var(--deck-border)] pt-[14px]">
              <div className="flex items-start justify-between gap-[10px]">
                <div className="min-w-0 flex-1 space-y-[6px]">
                  <div className="font-mono text-[11px] font-bold text-[var(--deck-text)]">
                    Install App (PWA)
                  </div>
                  {inAppBrowserName ? (
                    <div
                      role="alert"
                      className="border border-[var(--deck-amber)] bg-[var(--deck-amber-bg)] px-[10px] py-[8px] text-[11px] leading-[1.45] text-[var(--deck-amber)]"
                    >
                      Opened inside {inAppBrowserName}. Tap ⋮ → Open in Chrome
                      so your saved keys stay in Chrome and you can install the
                      app.
                    </div>
                  ) : (
                    <div className="text-[11px] leading-[1.45] text-[var(--deck-text-muted)]">
                      {isStandalone
                        ? "Installed and running as a standalone app. Updates load automatically when online."
                        : mobileChromium
                        ? "In Chrome, tap ⋮ → Install app (or Add to Home screen). Requires an internet connection."
                        : "Click the Install icon in Chrome's address bar (or ⋮ → Cast, save, and share → Install page as app). Requires an internet connection."}
                    </div>
                  )}
                </div>
                {!inAppBrowserName && isStandalone && (
                  <span className="shrink-0 font-mono text-[11px] font-bold text-[var(--deck-green)]">
                    Installed
                  </span>
                )}
              </div>
            </div>
          )}

          {/* Local Data Backup & Restore */}
          <div className="space-y-[10px] border-t border-[var(--deck-border)] pt-[14px]">
            <div className="flex flex-wrap items-center justify-between gap-[10px]">
              <div className="min-w-0 flex-1">
                <div className="font-mono text-[11px] font-bold text-[var(--deck-text)]">
                  Local Data Backup &amp; Restore
                </div>
                <div className="text-[11px] text-[var(--deck-text-muted)]">
                  Transfer sessions &amp; custom skills between devices (JSON
                  backup; API keys are never included). Use Export in the top
                  bar for readable Markdown.
                </div>
              </div>
              <div className="flex shrink-0 items-center gap-[6px]">
                <input
                  ref={fileInputRef}
                  type="file"
                  accept=".json,application/json"
                  onChange={handleSelectBackupFile}
                  aria-label="Choose NEURAL//DECK JSON backup file"
                  className="hidden"
                />
                <button
                  type="button"
                  onClick={() => fileInputRef.current?.click()}
                  className="px-chip-idle px-touch-ctrl flex h-[32px] cursor-pointer items-center gap-[5px] px-[10px] font-mono text-[11px] font-bold whitespace-nowrap text-[var(--deck-text)] hover:brightness-110"
                >
                  <PxImportIcon size={12} color="var(--deck-green)" />
                  <span>Import JSON</span>
                </button>
                <button
                  type="button"
                  onClick={onExportBackupJson}
                  className="px-chip-active px-touch-ctrl h-[32px] shrink-0 cursor-pointer px-[12px] font-mono text-[11px] font-bold whitespace-nowrap"
                >
                  {IS_NATIVE ? "Save JSON" : "Download JSON"}
                </button>
              </div>
            </div>

            {backupError && (
              <div
                role="alert"
                className="border border-[var(--deck-crimson)] bg-[var(--deck-crimson-bg)] px-[10px] py-[8px] font-mono text-[11px] text-[var(--deck-crimson)]"
              >
                {backupError}
              </div>
            )}

            {pendingBackup && pendingSummary && (
              <div className="space-y-[10px] border border-[var(--deck-cyan)] bg-[var(--deck-panel-alt)] p-[12px]">
                <div>
                  <div className="font-mono text-[11px] font-bold text-[var(--deck-cyan)]">
                    Ready to Import: {backupFileName || "backup.json"}
                  </div>
                  <div className="mt-[3px] font-mono text-[11px] text-[var(--deck-text)]">
                    {pendingSummary.sessionCount}{" "}
                    {pendingSummary.sessionCount === 1 ? "session" : "sessions"} ·{" "}
                    {pendingSummary.cardCount}{" "}
                    {pendingSummary.cardCount === 1 ? "idea" : "ideas"} ·{" "}
                    {pendingSummary.customSkillCount} custom{" "}
                    {pendingSummary.customSkillCount === 1 ? "skill" : "skills"}
                  </div>
                  <div className="mt-[2px] text-[11px] text-[var(--deck-text-muted)]">
                    Merge keeps your current sessions, local tuning, and theme
                    (updating matching IDs only if the backup is newer). Replace
                    All restores sessions, custom skills, tuning, and theme from
                    the backup. API keys are never touched.
                  </div>
                </div>
                <div className="flex flex-wrap items-center gap-[6px]">
                  <button
                    type="button"
                    onClick={() => handleConfirmImport("merge")}
                    className="px-btn-green px-touch-ctrl h-[30px] cursor-pointer px-[12px] font-mono text-[11px] font-bold"
                  >
                    Merge (Safe)
                  </button>
                  <button
                    type="button"
                    onClick={() => handleConfirmImport("replace")}
                    className="px-grave-badge px-touch-ctrl h-[30px] cursor-pointer px-[10px] font-mono text-[11px] font-bold text-[var(--deck-crimson)]"
                  >
                    Replace All
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setPendingBackup(null);
                      setBackupFileName("");
                    }}
                    className="px-chip-idle px-touch-ctrl h-[30px] cursor-pointer px-[10px] font-mono text-[11px] font-bold text-[var(--deck-text-muted)]"
                  >
                    Cancel
                  </button>
                </div>
              </div>
            )}
          </div>

          {/* Diagnostics */}
          <div className="border-t border-[var(--deck-border)] pt-[14px]">
            <div className="flex flex-wrap items-center justify-between gap-[10px]">
              <div className="min-w-0 flex-1">
                <div className="font-mono text-[11px] font-bold text-[var(--deck-text)]">
                  Diagnostics
                </div>
                <div className="font-mono text-[11px] text-[var(--deck-text-muted)]">
                  Build {buildLabel}
                </div>
              </div>
              <button
                type="button"
                onClick={() => {
                  void handleCopyDiagnosticsClick();
                }}
                className="px-chip-idle px-touch-ctrl h-[32px] shrink-0 cursor-pointer px-[12px] font-mono text-[11px] font-bold whitespace-nowrap text-[var(--deck-text)] hover:brightness-110"
              >
                {diagnosticsCopied ? "Copied!" : "Copy Diagnostics"}
              </button>
            </div>
          </div>
        </div>
    </NativeDialog>
  );
};
