# NEURAL//DECK code review (2026-11-22)

Scope: the whole repo at `ce128be` (HEAD), reviewed for correctness/state, server/AI/security, and mobile/Android/UX. Three reviewers worked from clean worktrees and an adversarial verifier re-checked every finding (36 raised → 32 survived; 4 refuted as duplicates or wrong).

**Status** is against the current `static-chromium-pwa` working tree (zero-server static Chromium PWA on Cloudflare Pages + Capacitor Android APK sharing one `dist/`):
✅ fixed / retired · 🟡 partly fixed · ⬜ open.

## Highest priority

| # | Status | Severity | Where | Finding & Resolution |
|---|---|---|---|---|
| 1 | ✅ | **High** | `src/utils/backupUtils.ts`, `src/components/OptionsDialog.tsx`, `src/App.tsx` | **Backup import implemented.** **Options → Local Data Backup & Restore** now provides **Import JSON** backed by `validateAndParseBackup` / `mergeBackupData` (`Merge (Safe)` and `Replace All` modes across `sessions`, `customSkills`, `tuning`, and `uiPrefs`; API keys are never included or overwritten). Covered by `src/utils/backupUtils.test.ts`. |
| 2 | ✅ | **High** (web) | `server.ts` (deleted) | **Open proxy retired.** `server.ts` and `/api/ai/chat` were deleted completely. Web builds now deploy as a zero-server static PWA on Cloudflare Pages (`public/_headers` CSP) and talk directly to Gemini or OpenRouter using the user's own API key (`src/ai/directProviders.ts`). |
| 3 | ✅ | Medium (web) | `src/App.tsx` (OAuth listener removed) | **OAuth `postMessage` retired.** OpenRouter OAuth PKCE and the cross-window `postMessage` listener were removed with `server.ts`; OpenRouter uses direct BYOK API key entry in Options. |
| 4 | ✅ | Medium | `src/utils/storage.ts`, `src/App.tsx`, `src/components/OptionsDialog.tsx` | **Storage quota errors surfaced.** `saveSessions`, `saveCustomSkills`, and `saveProviderKeys` all return `boolean` (`false` on `QuotaExceededError`). `App.tsx` tracks `storageFull` and `keySaveFailed`, surfacing a `"Local storage is full — new edits stay in memory until freed."` banner with a `"Backup JSON"` action and `"Save failed (storage full)"` key status. Covered by `src/utils/storageAndSync.test.ts`. |
| 5 | ✅ | Medium | `src/App.tsx` (`UndoAction`) | **Inverse undo implemented.** Toast Undo now applies inverse operations (`banish` → `reviveGraveyardEntry`, `delete` → restores removed cards, `purge` → re-inserts entry) via `updateSessionById` instead of restoring a stale whole-session snapshot. |
| 6 | ✅ | Medium | `src/ai/aiClient.ts` (`parseConvergenceBrief`, `parseSharpenedSeed`) | **JSON parsing guarded.** `parseConvergenceBrief` wraps `JSON.parse(extractJsonBlock(raw))` in `try/catch` and falls back to `{ heading: "Summary", body: raw.trim() }`. `parseSharpenedSeed` guards JSON parsing and throws a clean error instead of writing raw JSON into the seed box. |

## Android / APK & Static PWA readiness

| Status | Finding (original severity) | Resolution |
|---|---|---|
| ✅ | Every AI call and the OpenRouter OAuth flow depend on `server.ts`, which the APK doesn't have (critical) | `server.ts` is retired completely. Both the static Chromium web PWA and Capacitor Android APK call Gemini / OpenRouter **directly** via `src/ai/directProviders.ts` using user-supplied BYOK keys. |
| ✅ | Markdown download & JSON backup use `<a download href=blob:>`, which does nothing in the WebView yet toasts success (high) | `saveTextFile()` writes to app cache and opens the Android share sheet on native (`Save JSON`); success toast fires only after completion. |
| ✅ | No Android back-button handling: Back exits the app with a dialog open (medium) | Back closes the topmost App-level dialog/sheet, then minimizes. *Inline card editors/popovers aren't covered.* |
| ✅ | PWA service worker + "Install App" UI ship into the native build (medium) | `vite-plugin-pwa` and all service-worker generation were removed (`zero-SW` static PWA); `Install App (PWA)` guidance in Options is hidden on native (`!IS_NATIVE`). |
| ✅ | Fonts from Google Fonts at runtime: offline first launch falls back, third-party request every launch (low) | Self-hosted via `@fontsource` (Latin subsets), compliant with `font-src 'self'` CSP. |
| 🟡 | No safe-area handling; header/dock under system bars on Android 15 edge-to-edge (low) | APK: Capacitor 8 SystemBars pads the WebView (no `viewport-fit=cover`), dark `windowBackground`, light bar icons. **Not yet observed on a device.** iOS/PWA `black-translucent` still open. |
| ✅ | OpenRouter token is memory-only while provider choice persists; mobile status hint hidden (low) | Both web PWA and Android APK persist keys locally in `neural_deck_provider_keys_v1` (`saveProviderKeys`) and display the `"Add your ... API key to start sparking ideas."` banner across all widths. |
| ✅ | OpenRouter Disconnect uses undefined class `px-btn-crimson` (low) | Uses the existing `px-grave-badge` danger style (and Clear key control in `OptionsDialog.tsx`). |

## Correctness / state

| Status | Severity | Where | Finding & Resolution |
|---|---|---|---|
| ✅ | Medium (web) | `src/utils/tabSync.ts`, `src/App.tsx` | **Multi-tab `"storage"` sync implemented.** `App.tsx` listens to `window` `"storage"` events and delegates to `reconcileStorageEvent` to safely merge `sessions` (via `mergeBackupData`), `customSkills`, `providerKeys`, `tuning`, and `uiPrefs` across tabs. Covered by `src/utils/storageAndSync.test.ts`. |
| 🟡 | Low | `src/App.tsx` | Banish/Delete controls remain enabled during an AI branch/splice, though `branchCardWithSkill` and `executeMashup` now promote late results to root cards (`parentId: null, depth: 0`) if the parent card was removed mid-flight so no dangling `parentId` is created. |
| ✅ | Low | `src/App.tsx` (`handleSharpenSeed`) | Captures `targetSessionId` before the async call and checks `activeSessionIdRef.current === targetSessionId` before updating `seedPromptInput` / `previousSeedDraft`. |
| ✅ | Low | `src/App.tsx` (`Ctrl/Cmd+Enter`) | Checks `if (!isAnyAiBusy)` before calling `sparkRootIdeas()`, which also guards `if (isAnyAiBusy) return;`. |
| ✅ | Low | `src/utils/storage.ts` (`loadSessions`) | Unparseable stored sessions are preserved in `neural_deck_sessions_v1_corrupt_backup` (`CORRUPT_SESSIONS_BACKUP_KEY`) before resetting to the starter session. |
| ✅ | Low | `src/utils/treeUtils.ts` (`sessionToMarkdown`) | `formatIndentedLines` indents every line of multi-line fields and `balanceCodeFences` closes dangling triple-backtick fences. |

## Server / web-only

| Status | Severity | Where | Finding & Resolution |
|---|---|---|---|
| ✅ | Medium | `server.ts` (deleted) | In-memory OAuth PKCE state retired with `server.ts`. |
| ✅ | Medium | `server.ts` (deleted) | Fixed `APP_URL` OAuth callback retired with `server.ts`. |
| ✅ | Low | `server.ts`, `.env.example` (deleted) | Server-side `.env` loading retired; both web and mobile use client-side BYOK keys entered in Options. |
| ✅ | Low | `src/ai/directProviders.ts`, `src/App.tsx` | **AI request cancellation & timeouts.** `directProviders.ts` enforces request timeouts, and `App.tsx` wires `AbortController` (`cancelActiveAiRequest`) with a **Cancel** control in the active loading bar and brief synthesis panel across all AI operations. |
| ✅ | Low | `package.json` | `npm start` and the Express dev middleware were removed; `npm run dev` runs `vite` and `npm run preview` runs `vite preview`. |

## UX / accessibility / performance

| Status | Severity | Where | Finding & Resolution |
|---|---|---|---|
| ⬜ | Low | `src/App.tsx` | Every keystroke re-renders all cards with super-linear `countSubtree`; constraint edits re-serialize every session to storage. Noticeable on big decks on mid-range phones. |
| 🟡 | Low | `src/components/WorkstationRail.tsx`, `src/index.css` | Coarse-pointer controls use `.px-touch-ctrl` (`min-block-size: 38px`), improved from 18–30 px though slightly below 44–48 dp. |
| ✅ | Low | `src/components/SkillsSheet.tsx` | Custom-skill delete now requires an inline confirmation step (`Confirm` / `Cancel`) instead of one-tap deletion. |
| 🟡 | Low | `src/components/NativeDialog.tsx`, `src/components/DeckDialogs.tsx` | Modals and sheets now render via native top-layer `<dialog>` (`showModal()`) with `useId()` and `aria-labelledby`/`aria-label`. |
| ✅ | Low | `index.html`, `public/theme-init.js` | External `public/theme-init.js` applies the saved light theme class before first paint (`script-src 'self'` compliant), eliminating the dark flash. |
| ✅ | Low | `src/index.css` | Light-mode `.px-btn-cyan` updated to `--deck-cyan-btn-bg: #0369a1` with `#ffffff` text (~5.9:1 contrast, WCAG AA compliant). |

## Repo hygiene

| Status | Finding |
|---|---|
| ✅ | `package-lock.json` is kept in sync with `package.json`. |
| ✅ | `bun.lock` removed; `npm` (`package-lock.json`) is the sole package manager and lockfile. |
| ✅ | `.gitignore` ignores `node_modules/`, `dist/`, `.env`, `apk/`, `dev-dist/`, and `.worktrees/`. |
| ✅ | `dev-dist/` removed from git and ignored; `vite-plugin-pwa` was retired so no service worker build artifacts are generated. |
| ✅ | `"@google/genai": "^3.6.1"` pinned cleanly. |
| ✅ | `npm test` runs all 6 test suites (`treeUtils.test.ts`, `aiClient.test.ts`, `backupUtils.test.ts`, `staticAssets.test.ts`, `directProviders.test.ts`, `storageAndSync.test.ts`). |
| ✅ | `README.md` reconciled against the actual zero-server static PWA & direct BYOK codebase (removed stale Express/OAuth/`.env`/offline-first/`no backup import yet` claims; documented Cloudflare Pages deployment, 6 test suites, and JSON backup import/restore). |

## Notes on the Web PWA & Android build

- **Verified Gemini & OpenRouter model IDs (`src/ai/modelConfig.ts`, `src/ai/openRouterCatalog.ts`)**:
  - Gemini presets are centralized in `GEMINI_PRESETS`: `fast` uses `gemini-3.5-flash-lite` (`MINIMAL` thinking, replacing the stale `gemini-3.1-flash-lite`), `balanced` uses `gemini-4-hydrogen` (`MEDIUM` thinking), and `deep` uses `gemini-4-hydrogen` (`HIGH` thinking).
  - OpenRouter defaults to `openrouter/free` (`DEFAULT_OPENROUTER_MODEL`), retiring `google/gemini-2.5-flash` (`RETIRED_OPENROUTER_MODELS`), with live catalog fetch from OpenRouter `/models`.
- **Android APK security**: The APK is a **debug build** (debuggable, debug-signed). Fine for personal use, but anyone with USB access to an unlocked phone could inspect the WebView and stored API keys.
- `android:allowBackup="true"`: app data, including keys, can be included in Android's encrypted device backup.
