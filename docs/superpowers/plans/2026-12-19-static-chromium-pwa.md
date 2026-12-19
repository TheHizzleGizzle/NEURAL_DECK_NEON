# Static Zero-Server Chromium PWA Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Retire the Express proxy, OpenRouter OAuth, and `vite-plugin-pwa` so Local Dev, the free Cloudflare Pages Chromium PWA, and the Capacitor Android APK all ship from one static root-served `dist/` bundle using direct BYOK provider keys and a zero-service-worker static Web App Manifest.

**Architecture:** All builds invoke Gemini (`@google/genai`, statically imported) and OpenRouter (`fetch`) directly from the client using API keys persisted in `localStorage` (`neural_deck_provider_keys_v1`), gating only Capacitor shell behavior on `IS_NATIVE`. Static hosting on Cloudflare Pages serves `public/manifest.webmanifest`, an extracted `public/theme-init.js` boot script, and `public/_headers` with strict CSP and `Cache-Control: no-cache` HTML rules so online launches always load fresh deploys without a service worker. Client reliability adds `AbortController` request cancellation, cross-tab `"storage"` synchronization reusing `updatedAt` merge logic, quota-safe key persistence, action-gated onboarding, and key-redacted diagnostics.

**Tech Stack:** React 19, TypeScript 5.8, Vite 6, Tailwind CSS v4, Capacitor 8, `@google/genai`, Node `node:test` via `tsx --test`, Cloudflare Pages (`public/_headers`).

**Spec:** `C:/Users/wcmot/.gemini/antigravity/brain/9249a8a4-6cfc-4881-b334-ecc20b4ba499/concepts_brief.md`

## Global Constraints

- One static `dist/` build served at root `/` must feed both Cloudflare Pages (`*.pages.dev`, free tier) and `npm run android:apk` (`cap sync android`).
- Delete `server.ts`, `.env.example`, `bun.lock`, `express`, `@types/express`, `vite-plugin-pwa`, `DIRECT_PROVIDER_MODE`, `/api/*` and `/auth/*` client paths, OpenRouter OAuth PKCE code, `PWAInstallButton`, and `usePWAInstall`; keep `tsx` and `@types/node` for `npm test`.
- Zero service worker in production or dev; unconditionally unregister legacy service workers when `!IS_NATIVE`; never promise offline caching or cold-start offline launching in UI copy or docs.
- Exact `public/_headers` CSP on `/*`: `Content-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self' https://generativelanguage.googleapis.com https://openrouter.ai; object-src 'none'; base-uri 'self'; frame-ancestors 'none'`, plus `Referrer-Policy: strict-origin`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`.
- Exact cache rules in `public/_headers`: `Cache-Control: no-cache` on `/`, `/index.html`, `/manifest.webmanifest`, and `/theme-init.js`; `Cache-Control: public, max-age=31536000, immutable` on `/assets/*`.
- Paste-only BYOK keys persisted exclusively in `neural_deck_provider_keys_v1`, never included in JSON backups or diagnostics output.
- Model lifecycle floor: replace `gemini-3.1-flash-lite` with `gemini-3.5-flash-lite` (Fast), keep `gemini-4-hydrogen` (Balanced/Deep), remove retired `google/gemini-2.5-flash`, and default OpenRouter to `openrouter/free`.
- All modules imported by unit tests must remain free of top-level `window`/`localStorage` access so `npm test` (`tsx --test` in Node) stays green without DOM dependencies.

## Review Focus

- **Corrupted or cleared cross-tab `storage` events (`newValue: null` or malformed JSON):** Sibling tab clearing site data or writing truncated JSON must never crash the open tab or wipe valid in-memory sessions/keys. *(Pinned in Task 3)*
- **Raw API keys echoed inside provider errors or copied diagnostics:** If an error message contains `AIza...`, `sk-or-...`, or a `Bearer` token, formatted errors and `"Copy Diagnostics"` must redact every secret before the user shares them. *(Pinned in Tasks 2 and 3)*
- **User cancelling an in-flight AI request (or during a retry backoff):** Aborting must immediately stop retries, throw a cancellable sentinel without popping `ErrorDialog`, and leave diagnostics `lastError` untouched. *(Pinned in Tasks 2 and 5)*
- **CSP or stale-SW regressions in static assets or built `dist/`:** Reintroducing an inline `<script>` in `index.html`, omitting `/` from `public/_headers`, or emitting `sw.js`/`workbox-*.js` into `dist/` must fail automated contract checks. *(Pinned in Tasks 1 and 6)*
- **Whitespace-padded keys, swapped provider keys, or pre-existing saved retired model IDs:** Trimming whitespace on save, warning when `sk-or-` is entered in Gemini (or `AIza` in OpenRouter), returning `false` on quota failure, and auto-migrating saved `google/gemini-2.5-flash` to `openrouter/free` prevent silent first-run failures. *(Pinned in Tasks 2 and 3)*

---

## File Structure

- **Build, Hosting & Static PWA Shell (Task 1)**
  - Delete: `server.ts`, `.env.example`, `bun.lock`
  - Create: `public/manifest.webmanifest` (static Web App Manifest), `public/theme-init.js` (CSP-safe light-theme pre-paint script), `public/_headers` (Cloudflare Pages CSP + cache policy), `src/utils/staticAssets.test.ts` (contract tests for manifest, `index.html`, and `_headers`)
  - Modify: `package.json`, `tsconfig.json`, `vite.config.ts`, `index.html`, `src/vite-env.d.ts`, `src/main.tsx`
- **Model Registry & Hardened Direct AI Transport (Task 2)**
  - Create: `src/ai/modelConfig.ts` (Gemini preset metadata, footer label formatter, key-prefix sanity checker), `src/ai/directProviders.test.ts`
  - Modify: `src/types/deck.ts` (`OpenRouterModelInfo.isFree`, `ProviderKeys` doc comment), `src/ai/openRouterCatalog.ts` (`openrouter/free` default, remove `google/gemini-2.5-flash`, mark free models), `src/ai/directProviders.ts` (static `@google/genai` import, `AbortSignal`, no `429` retry, plain-English key-redacted errors, `live` catalog flag)
- **Storage Durability, Cross-Tab Sync, Browser Env & Diagnostics (Task 3)**
  - Create: `src/utils/tabSync.ts` (reconciles `storage` events using `backupUtils` `updatedAt` merge), `src/utils/browserEnv.ts` (in-app browser, standalone, and mobile Chromium detection), `src/utils/diagnostics.ts` (secret redactor + key-redacted diagnostics report), `src/utils/storageAndSync.test.ts`
  - Modify: `src/utils/storage.ts` (export key constants, `saveProviderKeys(): boolean`, default `openrouter/free`, migrate retired `google/gemini-2.5-flash`)
- **Direct BYOK Client & Static PWA UI Unification (Task 4)**
  - Delete: `src/components/PWAInstallButton.tsx`, `src/hooks/usePWAInstall.ts`
  - Modify: `src/ai/aiClient.ts`, `src/ai/aiClient.test.ts`, `src/platform/native.ts`, `src/components/OptionsDialog.tsx`, `src/components/OfflineIndicator.tsx`, `src/components/WorkstationRail.tsx`, `src/App.tsx`
- **Onboarding, Cancellation, Cross-Tab Wiring & Backup Reconciliation (Task 5)**
  - Modify: `src/utils/backupUtils.ts`, `src/utils/backupUtils.test.ts`, `src/components/DeckDialogs.tsx`, `src/App.tsx`
- **Documentation & End-to-End Build Verification (Task 6)**
  - Modify: `README.md`, `docs/CODE_REVIEW.md`

---

### Task 1: Retire Express Server & Switch to Zero-SW Static PWA + Cloudflare Pages Headers

**Files:**
- Delete: `server.ts`, `.env.example`, `bun.lock`
- Create: `public/manifest.webmanifest`, `public/theme-init.js`, `public/_headers`, `src/utils/staticAssets.test.ts`
- Modify: `package.json:6-42`, `tsconfig.json:19`, `vite.config.ts:1-55`, `index.html:1-39`, `src/vite-env.d.ts:1-2`, `src/main.tsx:1-38`
- Test: `src/utils/staticAssets.test.ts`

**Interfaces:**
- Consumes: `IS_NATIVE` from `src/platform/native.ts`
- Produces:
  - Compile-time globals declared in `src/vite-env.d.ts` and defined in `vite.config.ts`: `declare const __APP_VERSION__: string;` and `declare const __BUILD_SHA__: string;`
  - Static public assets copied verbatim to `dist/`: `/manifest.webmanifest`, `/theme-init.js`, `/_headers`
  - `npm run dev` (`vite`), `npm run preview` (`vite preview`), `npm run build` (`vite build`), `npm run lint`, `npm test`

- [ ] **Step 1: Write the failing static PWA & security-header contract test**

Create `src/utils/staticAssets.test.ts` using `node:test`, `node:assert/strict`, and `node:fs` (reading files relative to `process.cwd()`):

```ts
import test from "node:test";
import assert from "node:assert/strict";
import { existsSync, readFileSync } from "node:fs";
import { resolve } from "node:path";

const root = process.cwd();

test("static PWA manifest is valid JSON and all icon paths exist in public/", () => {
  const manifestPath = resolve(root, "public/manifest.webmanifest");
  assert.equal(existsSync(manifestPath), true);
  const manifest = JSON.parse(readFileSync(manifestPath, "utf8")) as {
    id: string;
    name: string;
    short_name: string;
    display: string;
    start_url: string;
    scope: string;
    icons: Array<{ src: string; sizes: string; type: string; purpose?: string }>;
  };

  assert.equal(manifest.id, "/");
  assert.equal(manifest.name, "NEURAL//DECK");
  assert.equal(manifest.display, "standalone");
  assert.equal(manifest.start_url, "/");
  assert.equal(manifest.scope, "/");
  assert.ok(manifest.icons.length >= 3);
  for (const icon of manifest.icons) {
    assert.ok(icon.src.startsWith("/"));
    assert.equal(existsSync(resolve(root, "public", icon.src.slice(1))), true);
  }
});

test("index.html links manifest and external theme-init.js with zero inline scripts", () => {
  const html = readFileSync(resolve(root, "index.html"), "utf8");
  assert.match(html, /<link\s+rel="manifest"\s+href="\/manifest\.webmanifest"\s*\/>/);
  assert.match(html, /<script\s+src="\/theme-init\.js"><\/script>/);
  const inlineScripts = [...html.matchAll(/<script(?![^>]*\bsrc=)[^>]*>/gi)];
  assert.equal(inlineScripts.length, 0);
  assert.equal(existsSync(resolve(root, "public/theme-init.js")), true);
});

test("Cloudflare Pages public/_headers enforces strict CSP and no-cache HTML rules", () => {
  const headers = readFileSync(resolve(root, "public/_headers"), "utf8");
  assert.match(
    headers,
    /Content-Security-Policy:\s*default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self' https:\/\/generativelanguage\.googleapis\.com https:\/\/openrouter\.ai; object-src 'none'; base-uri 'self'; frame-ancestors 'none'/
  );
  assert.match(headers, /Referrer-Policy:\s*strict-origin/);
  assert.match(headers, /X-Content-Type-Options:\s*nosniff/);
  assert.match(headers, /X-Frame-Options:\s*DENY/);
  assert.match(headers, /^\/\r?\n\s+Cache-Control:\s*no-cache/m);
  assert.match(headers, /^\/index\.html\r?\n\s+Cache-Control:\s*no-cache/m);
  assert.match(headers, /^\/manifest\.webmanifest\r?\n\s+Cache-Control:\s*no-cache/m);
  assert.match(headers, /^\/theme-init\.js\r?\n\s+Cache-Control:\s*no-cache/m);
  assert.match(headers, /^\/assets\/\*\r?\n\s+Cache-Control:\s*public, max-age=31536000, immutable/m);
});

test("retired server files and stale lockfile are removed", () => {
  assert.equal(existsSync(resolve(root, "server.ts")), false);
  assert.equal(existsSync(resolve(root, ".env.example")), false);
  assert.equal(existsSync(resolve(root, "bun.lock")), false);
});
```

- [ ] **Step 2: Run the new test to verify it fails**

Run: `npx tsx --test src/utils/staticAssets.test.ts`
Expected: FAIL on all 4 tests (`manifest.webmanifest` missing, inline script in `index.html`, `_headers` missing, `server.ts` exists).

- [ ] **Step 3: Delete retired files and create static PWA & Cloudflare Pages assets**

1. Delete `server.ts`, `.env.example`, and `bun.lock`.
2. Create `public/manifest.webmanifest` with the exact manifest fields previously configured in `vite.config.ts:13-44` (`id: "/"`, `name: "NEURAL//DECK"`, `short_name: "NEURAL//DECK"`, `description`, `theme_color: "#080A12"`, `background_color: "#080A12"`, `display: "standalone"`, `start_url: "/"`, `scope: "/"`, and the 3 icons `/pwa-192x192.png`, `/pwa-512x512.png`, `/pwa-maskable-512x512.png`).
3. Create `public/theme-init.js` containing the exact pre-paint light-theme IIFE extracted from `index.html:10-17` (reading `neural_deck_ui_prefs_v1`, removing `dark` class on `document.documentElement`, and setting `<meta name="theme-color">` to `#EEF2F8` inside `try/catch`).
4. Create `public/_headers`:

```text
/*
  Content-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self' https://generativelanguage.googleapis.com https://openrouter.ai; object-src 'none'; base-uri 'self'; frame-ancestors 'none'
  Referrer-Policy: strict-origin
  X-Content-Type-Options: nosniff
  X-Frame-Options: DENY

/
  Cache-Control: no-cache

/index.html
  Cache-Control: no-cache

/manifest.webmanifest
  Cache-Control: no-cache

/theme-init.js
  Cache-Control: no-cache

/assets/*
  Cache-Control: public, max-age=31536000, immutable
```

5. Update `index.html`: replace the inline `<script>...</script>` block (`lines 9-18`) with `<script src="/theme-init.js"></script>` and add `<link rel="manifest" href="/manifest.webmanifest" />` in `<head>`.

- [ ] **Step 4: Update build config, dependencies, and web bootstrap (`src/main.tsx`)**

1. In `package.json`:
   - Set `"dev": "vite"`, add `"preview": "vite preview"`, remove `"start"`.
   - Append `src/utils/staticAssets.test.ts` to `"test"`.
   - Remove `"express"` from `dependencies`; remove `"@types/express"` and `"vite-plugin-pwa"` from `devDependencies`. Keep `"tsx"` and `"@types/node"`.
   - Run `npm install` to re-sync `package-lock.json`.
2. In `tsconfig.json:19`: change `"include"` to `["src", "vite.config.ts"]`.
3. In `src/vite-env.d.ts`: remove `/// <reference types="vite-plugin-pwa/client" />` and add `declare const __APP_VERSION__: string;` and `declare const __BUILD_SHA__: string;`.
4. In `vite.config.ts`:
   - Remove `VitePWA` import/plugin and `server: { hmr: false }`.
   - Resolve `buildSha` from `process.env.CF_PAGES_COMMIT_SHA?.slice(0, 7)` falling back to `execSync("git rev-parse --short HEAD")` (in `try/catch`) falling back to `"dev"`.
   - Read `version` from `package.json` (`process.env.npm_package_version || pkg.version`) and expose `define: { __APP_VERSION__: JSON.stringify(version), __BUILD_SHA__: JSON.stringify(buildSha) }`.
5. In `src/main.tsx`:
   - Remove `import { registerSW } from "virtual:pwa-register";`.
   - On `!IS_NATIVE`:
     - Unconditionally run `navigator.serviceWorker?.getRegistrations().then(...)` to unregister every legacy Workbox registration in both dev and prod.
     - Add a `window.addEventListener("vite:preloadError", ...)` handler using a `sessionStorage` one-shot guard (`neural_deck_preload_reload_v1`) that reloads once on a stale chunk error.
     - If `window.matchMedia("(display-mode: standalone)").matches`, call `void navigator.storage?.persist?.()`.

- [ ] **Step 5: Run tests, type-check, and production build**

Run: `npm run lint; if ($LASTEXITCODE -eq 0) { npm test }; if ($LASTEXITCODE -eq 0) { npm run build }`
Expected: PASS — 0 TypeScript errors, all tests pass including `staticAssets.test.ts`, and `dist/` builds cleanly with zero `sw.js` or `workbox-*.js` files.

- [ ] **Step 6: Commit**

```powershell
git add -A
git commit -m "chore: retire Express server and switch to zero-SW static PWA on Cloudflare Pages"
```

---

### Task 2: Centralize Model Config, Update OpenRouter Catalog & Harden Direct AI Transport

**Files:**
- Create: `src/ai/modelConfig.ts`, `src/ai/directProviders.test.ts`
- Modify: `src/types/deck.ts:95-109`, `src/ai/openRouterCatalog.ts:1-42`, `src/ai/directProviders.ts:1-255`, `package.json:11`
- Test: `src/ai/directProviders.test.ts`

**Interfaces:**
- Consumes: `AiProvider`, `DeckTuningConfig`, `OpenRouterModelInfo`, `ProviderKeys`, `ReasoningPreset` from `src/types/deck.ts`
- Produces:
  - From `src/ai/modelConfig.ts`:
    - `export interface GeminiPresetInfo { id: ReasoningPreset; model: string; label: string; shortDesc: string; thinkingLevel: "MINIMAL" | "MEDIUM" | "HIGH"; }`
    - `export const GEMINI_PRESETS: Record<ReasoningPreset, GeminiPresetInfo>`
    - `export function getGeminiPresetInfo(preset: ReasoningPreset): GeminiPresetInfo`
    - `export function getKeyPrefixWarning(provider: AiProvider, key: string): string | null`
    - `export function formatActiveEngineLabel(tuning: DeckTuningConfig, keys: ProviderKeys): string`
  - From `src/ai/openRouterCatalog.ts`:
    - `export const DEFAULT_OPENROUTER_MODEL = "openrouter/free";`
    - `export const RETIRED_OPENROUTER_MODELS: ReadonlySet<string>` (contains `"google/gemini-2.5-flash"`)
    - `export const FEATURED_OPENROUTER_MODELS: OpenRouterModelInfo[]` (first entry is `openrouter/free` with `isFree: true`)
    - `export function buildOpenRouterCatalog(json: unknown): OpenRouterModelInfo[]`
  - From `src/ai/directProviders.ts`:
    - `export class AiRequestCancelledError extends Error`
    - `export function isRequestCancelledError(err: unknown): boolean`
    - `export function isAuthOrBillingError(message: string): boolean`
    - `export function isRetryableError(err: unknown): boolean`
    - `export function formatProviderError(err: unknown, provider?: AiProvider): string`
    - `export interface DirectChatParams { tuning: DeckTuningConfig; keys: ProviderKeys; systemPrompt: string; userPrompt: string; expectJson: boolean; signal?: AbortSignal; }`
    - `export async function runDirectChat(params: DirectChatParams): Promise<string>`
    - `export async function fetchOpenRouterCatalogDirect(): Promise<{ featured: OpenRouterModelInfo[]; models: OpenRouterModelInfo[]; live: boolean }>`

- [ ] **Step 1: Write the failing unit tests for model config, OpenRouter catalog, error formatting, retries, and abort**

Create `src/ai/directProviders.test.ts`:

```ts
import test from "node:test";
import assert from "node:assert/strict";
import {
  formatActiveEngineLabel,
  getGeminiPresetInfo,
  getKeyPrefixWarning,
} from "./modelConfig";
import {
  DEFAULT_OPENROUTER_MODEL,
  FEATURED_OPENROUTER_MODELS,
  buildOpenRouterCatalog,
} from "./openRouterCatalog";
import {
  AiRequestCancelledError,
  fetchOpenRouterCatalogDirect,
  formatProviderError,
  isAuthOrBillingError,
  isRequestCancelledError,
  isRetryableError,
  runDirectChat,
} from "./directProviders";
import type { DeckTuningConfig } from "../types/deck";

const baseTuning: DeckTuningConfig = {
  provider: "openrouter",
  openRouterModel: DEFAULT_OPENROUTER_MODEL,
  reasoningPreset: "balanced",
  divergence: "balanced",
  globalContext: "",
};

test("Gemini presets use gemini-3.5-flash-lite for fast and format active engine accurately", () => {
  assert.equal(getGeminiPresetInfo("fast").model, "gemini-3.5-flash-lite");
  assert.equal(getGeminiPresetInfo("fast").thinkingLevel, "MINIMAL");
  assert.equal(getGeminiPresetInfo("balanced").model, "gemini-4-hydrogen");
  assert.equal(getGeminiPresetInfo("deep").thinkingLevel, "HIGH");

  assert.equal(
    formatActiveEngineLabel(
      { ...baseTuning, provider: "gemini", reasoningPreset: "fast" },
      { geminiApiKey: "AIzaValidKey123456", openRouterApiKey: "" }
    ),
    "Gemini 3.5 Flash-Lite · balanced"
  );
  assert.equal(
    formatActiveEngineLabel(
      { ...baseTuning, provider: "gemini", reasoningPreset: "fast" },
      { geminiApiKey: "", openRouterApiKey: "" }
    ),
    "Gemini (Add key in Options)"
  );
});

test("getKeyPrefixWarning flags swapped Gemini and OpenRouter keys only", () => {
  assert.match(getKeyPrefixWarning("gemini", "sk-or-v1-abc123") ?? "", /OpenRouter/i);
  assert.match(getKeyPrefixWarning("openrouter", "AIzaSyAbc123456") ?? "", /Gemini/i);
  assert.equal(getKeyPrefixWarning("gemini", "AIzaSyAbc123456"), null);
  assert.equal(getKeyPrefixWarning("openrouter", "sk-or-v1-abc123"), null);
  assert.equal(getKeyPrefixWarning("gemini", "   "), null);
});

test("OpenRouter catalog defaults to openrouter/free, drops retired gemini-2.5-flash, and tags free models", () => {
  assert.equal(FEATURED_OPENROUTER_MODELS[0].id, "openrouter/free");
  assert.equal(FEATURED_OPENROUTER_MODELS[0].isFree, true);
  assert.equal(
    FEATURED_OPENROUTER_MODELS.some((m) => m.id === "google/gemini-2.5-flash"),
    false
  );

  const merged = buildOpenRouterCatalog({
    data: [
      { id: "google/gemini-2.5-flash", name: "Retired Flash" },
      { id: "google/gemma-4:free", name: "Gemma 4 Free", pricing: { prompt: "0", completion: "0" } },
      { id: "vendor/paid-model", name: "Paid", pricing: { prompt: "0.001", completion: "0.002" } },
    ],
  });
  assert.equal(merged.some((m) => m.id === "google/gemini-2.5-flash"), false);
  assert.equal(merged.find((m) => m.id === "google/gemma-4:free")?.isFree, true);
  assert.equal(merged.find((m) => m.id === "vendor/paid-model")?.isFree, false);
});

test("429 is never retried, auth/402/network errors map to plain English, and echoed keys are redacted", () => {
  assert.equal(isRetryableError(new Error("HTTP 429 Too Many Requests")), false);
  assert.equal(isRetryableError(new Error("HTTP 503 UNAVAILABLE")), true);

  const authMsg = formatProviderError(
    new Error("HTTP 401: Invalid API key AIzaSySecretKey999999"),
    "gemini"
  );
  assert.match(authMsg, /Options > AI Engine/i);
  assert.doesNotMatch(authMsg, /AIzaSySecretKey/);
  assert.equal(isAuthOrBillingError(authMsg), true);

  const paywallMsg = formatProviderError(
    new Error("OpenRouter (anthropic/claude-sonnet-4): HTTP 402: Insufficient credits for sk-or-v1-secret999999"),
    "openrouter"
  );
  assert.match(paywallMsg, /Free Auto|credits/i);
  assert.doesNotMatch(paywallMsg, /sk-or-v1-secret/);
  assert.equal(isAuthOrBillingError(paywallMsg), true);

  const rateMsg = formatProviderError(new Error("HTTP 429 RESOURCE_EXHAUSTED"), "gemini");
  assert.match(rateMsg, /rate limit/i);

  const netMsg = formatProviderError(new TypeError("Failed to fetch"), "openrouter");
  assert.match(netMsg, /internet connection|reach/i);
});

test("runDirectChat honors AbortSignal cancellation without retrying or throwing raw errors", async (t) => {
  const originalFetch = globalThis.fetch;
  let calls = 0;
  globalThis.fetch = (async (_url: unknown, init?: RequestInit) => {
    calls += 1;
    return new Promise((_resolve, reject) => {
      init?.signal?.addEventListener("abort", () => {
        reject(new DOMException("Aborted", "AbortError"));
      });
    });
  }) as typeof fetch;
  t.after(() => {
    globalThis.fetch = originalFetch;
  });

  const controller = new AbortController();
  const pending = runDirectChat({
    tuning: baseTuning,
    keys: { geminiApiKey: "", openRouterApiKey: "  sk-or-v1-test123  " },
    systemPrompt: "sys",
    userPrompt: "hello",
    expectJson: true,
    signal: controller.signal,
  });
  controller.abort();

  await assert.rejects(pending, (err: unknown) => {
    assert.ok(err instanceof AiRequestCancelledError);
    assert.equal(isRequestCancelledError(err), true);
    return true;
  });
  assert.equal(calls, 1);
});

test("fetchOpenRouterCatalogDirect reports live=false on network error and live=true on success", async (t) => {
  const originalFetch = globalThis.fetch;
  t.after(() => {
    globalThis.fetch = originalFetch;
  });

  globalThis.fetch = (async () => {
    throw new TypeError("Failed to fetch");
  }) as typeof fetch;
  const fallback = await fetchOpenRouterCatalogDirect();
  assert.equal(fallback.live, false);
  assert.equal(fallback.featured[0].id, "openrouter/free");

  globalThis.fetch = (async () =>
    new Response(
      JSON.stringify({ data: [{ id: "demo/free-one:free", name: "Demo Free" }] }),
      { status: 200, headers: { "Content-Type": "application/json" } }
    )) as typeof fetch;
  const live = await fetchOpenRouterCatalogDirect();
  assert.equal(live.live, true);
  assert.ok(live.models.some((m) => m.id === "demo/free-one:free" && m.isFree));
});
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `npx tsx --test src/ai/directProviders.test.ts`
Expected: FAIL (`Cannot find module './modelConfig'`).

- [ ] **Step 3: Implement `src/types/deck.ts`, `src/ai/modelConfig.ts`, `src/ai/openRouterCatalog.ts`, and `src/ai/directProviders.ts`**

1. Update `src/types/deck.ts:95-109`: add `isFree?: boolean;` to `OpenRouterModelInfo`, and update the `ProviderKeys` JSDoc comment so it reflects direct BYOK usage across both Web PWA and Android APK.
2. Create `src/ai/modelConfig.ts`:
   - Define `GEMINI_PRESETS` with:
     - `fast`: `{ id: "fast", model: "gemini-3.5-flash-lite", label: "Gemini 3.5 Flash-Lite", shortDesc: "Quick rapid-fire drafts", thinkingLevel: "MINIMAL" }`
     - `balanced`: `{ id: "balanced", model: "gemini-4-hydrogen", label: "Gemini 4", shortDesc: "Default Gemini 4 depth", thinkingLevel: "MEDIUM" }`
     - `deep`: `{ id: "deep", model: "gemini-4-hydrogen", label: "Gemini 4 (Deep)", shortDesc: "Max strategic reasoning", thinkingLevel: "HIGH" }`
   - Implement `getGeminiPresetInfo`, `getKeyPrefixWarning` (flagging `sk-or-` in Gemini and `AIza` in OpenRouter after `.trim()`), and `formatActiveEngineLabel` (showing `${presetInfo.label} · ${tuning.divergence}` when Gemini key exists, `"Gemini (Add key in Options)"` when missing, model short name when OpenRouter key exists, `"OpenRouter (Add key in Options)"` when missing).
3. Update `src/ai/openRouterCatalog.ts`:
   - Export `DEFAULT_OPENROUTER_MODEL = "openrouter/free"` and `RETIRED_OPENROUTER_MODELS = new Set(["google/gemini-2.5-flash"])`.
   - Replace `google/gemini-2.5-flash` in `FEATURED_OPENROUTER_MODELS` and put `{ id: "openrouter/free", name: "OpenRouter · Free Auto", isFree: true }` as index `0` ahead of `anthropic/claude-sonnet-4`, `openai/gpt-4.1`, `openai/o4-mini`, `deepseek/deepseek-r1`, `meta-llama/llama-4-maverick`.
   - In `buildOpenRouterCatalog`, skip IDs in `RETIRED_OPENROUTER_MODELS` and set `isFree: item.id === "openrouter/free" || item.id.endsWith(":free") || (pricing?.prompt === "0" && pricing?.completion === "0")`.
4. Update `src/ai/directProviders.ts`:
   - Replace lazy `await import("@google/genai")` with static top-level `import { GoogleGenAI, ThinkingLevel } from "@google/genai";`.
   - Use `getGeminiPresetInfo(preset)` instead of local `resolveGeminiConfig`, and fallback invalid or retired `tuning.openRouterModel` to `DEFAULT_OPENROUTER_MODEL`.
   - Export `AiRequestCancelledError`, `isRequestCancelledError`, `isAuthOrBillingError`, `isRetryableError`, and `formatProviderError`.
   - Remove `"429"` from `isRetryableError` (retry only transient `503`, `UNAVAILABLE`, `ECONNRESET`, `ETIMEDOUT`, `Failed to fetch`, `NetworkError`).
   - Combine caller `signal` with `AbortSignal.timeout(REQUEST_TIMEOUT_MS)` via `AbortSignal.any` in both `runGeminiDirect` (`config.abortSignal`) and `fetchWithTimeout`. Check `if (params.signal?.aborted) throw new AiRequestCancelledError();` at the entry of `runDirectChat`, make retry delay abort-aware, and on any abort throw `new AiRequestCancelledError()` immediately without retrying.
   - In `formatProviderError(err, provider)`: scrub any `AIza[A-Za-z0-9_-]{8,}`, `sk-or-[A-Za-z0-9_-]{8,}`, or `Bearer\s+\S+` tokens to `[REDACTED]`, then map `401`/`403`/`API_KEY_INVALID`/`PERMISSION_DENIED`, `402`, `429`/`RESOURCE_EXHAUSTED`, and network fetch failures to plain-English guidance preserving the HTTP status code.
   - Update `fetchOpenRouterCatalogDirect` to return `{ featured, models, live: true }` on HTTP 200 and `{ featured, models: FEATURED_OPENROUTER_MODELS, live: false }` on non-OK or catch.
5. Add `src/ai/directProviders.test.ts` to `"test"` in `package.json`.

- [ ] **Step 4: Run tests and type-check**

Run: `npm run lint; if ($LASTEXITCODE -eq 0) { npm test }`
Expected: PASS — all tests in `treeUtils.test.ts`, `aiClient.test.ts`, `backupUtils.test.ts`, `staticAssets.test.ts`, and `directProviders.test.ts` pass.

- [ ] **Step 5: Commit**

```powershell
git add src/types/deck.ts src/ai/modelConfig.ts src/ai/openRouterCatalog.ts src/ai/directProviders.ts src/ai/directProviders.test.ts package.json
git commit -m "feat(ai): centralize model config, update catalog defaults, and harden direct transport"
```

---

### Task 3: Storage Durability, Cross-Tab Sync, Browser Env & Key-Redacted Diagnostics

**Files:**
- Create: `src/utils/tabSync.ts`, `src/utils/browserEnv.ts`, `src/utils/diagnostics.ts`, `src/utils/storageAndSync.test.ts`
- Modify: `src/utils/storage.ts:13-159`, `package.json:11`
- Test: `src/utils/storageAndSync.test.ts`

**Interfaces:**
- Consumes:
  - `BrainstormSession`, `CreativeSkill`, `DeckTuningConfig`, `ProviderKeys`, `UiPreferences` from `src/types/deck.ts`
  - `DEFAULT_OPENROUTER_MODEL`, `RETIRED_OPENROUTER_MODELS` from `src/ai/openRouterCatalog.ts`
  - `mergeBackupData`, `validateAndParseBackup` from `src/utils/backupUtils.ts`
- Produces:
  - From `src/utils/storage.ts`:
    - Exported key constants: `SESSIONS_KEY`, `CUSTOM_SKILLS_KEY`, `ACTIVE_SESSION_KEY`, `TUNING_KEY`, `UI_PREFS_KEY`, `PROVIDER_KEYS_KEY`
    - `export function saveProviderKeys(keys: ProviderKeys): boolean` (trims keys, returns `false` on storage failure)
    - `export function estimateLocalStorageBytes(): number` (measures UTF-16 byte length of non-secret keys safely without reading key values)
  - From `src/utils/tabSync.ts`:
    - `export interface StorageSyncPatch { sessions?: BrainstormSession[]; customSkills?: CreativeSkill[]; providerKeys?: ProviderKeys; tuning?: DeckTuningConfig; uiPrefs?: UiPreferences; }`
    - `export function reconcileStorageEvent(key: string | null, newValue: string | null, currentSessions: BrainstormSession[], currentCustomSkills: CreativeSkill[]): StorageSyncPatch | null`
  - From `src/utils/browserEnv.ts`:
    - `export function detectInAppBrowser(userAgent: string): string | null`
    - `export function isMobileChromium(userAgent: string): boolean`
    - `export function isStandaloneDisplayMode(): boolean`
  - From `src/utils/diagnostics.ts`:
    - `export function redactSecrets(input: string): string`
    - `export interface DiagnosticsInput { appVersion: string; buildSha: string; isNative: boolean; isStandalone: boolean; inAppBrowser: string | null; isOnline: boolean; provider: DeckTuningConfig["provider"]; activeModel: string; hasGeminiKey: boolean; hasOpenRouterKey: boolean; sessionCount: number; storageApproxKb: number; storageFull: boolean; lastError: string | null; }`
    - `export function buildDiagnosticsReport(input: DiagnosticsInput): string`

- [ ] **Step 1: Write failing unit tests for storage quota handling, retired-model migration, tab sync, browser detection, and secret-redacted diagnostics**

Create `src/utils/storageAndSync.test.ts` using a temporary in-memory `Storage` stub assigned to `globalThis.localStorage` and restored in `t.after(...)`:

```ts
import test from "node:test";
import assert from "node:assert/strict";
import {
  CUSTOM_SKILLS_KEY,
  PROVIDER_KEYS_KEY,
  SESSIONS_KEY,
  TUNING_KEY,
  getDefaultTuning,
  loadProviderKeys,
  loadTuningConfig,
  saveProviderKeys,
} from "./storage";
import { reconcileStorageEvent } from "./tabSync";
import { detectInAppBrowser, isMobileChromium } from "./browserEnv";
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
  const prev = globalThis.localStorage;
  Object.defineProperty(globalThis, "localStorage", { value: mock, configurable: true });
  return {
    store,
    restore: () =>
      Object.defineProperty(globalThis, "localStorage", { value: prev, configurable: true }),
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
  const mobileChrome =
    "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Mobile Safari/537.36";
  assert.equal(detectInAppBrowser(mobileChrome), null);
  assert.equal(isMobileChromium(mobileChrome), true);
  assert.equal(
    isMobileChromium("Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/135.0.0.0 Safari/537.36"),
    false
  );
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
    activeModel: "gemini-3.5-flash-lite",
    hasGeminiKey: true,
    hasOpenRouterKey: false,
    sessionCount: 2,
    storageApproxKb: 14,
    storageFull: false,
    lastError: "HTTP 401 for key AIzaSySecretLeak99999",
  });

  assert.match(report, /version: 1\.0\.0 \(abc1234\)/);
  assert.match(report, /platform: web-pwa-standalone/);
  assert.match(report, /geminiKeySaved: true/);
  assert.match(report, /openRouterKeySaved: false/);
  assert.doesNotMatch(report, /AIzaSySecretLeak/);
  assert.match(report, /\[REDACTED\]/);
});
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `npx tsx --test src/utils/storageAndSync.test.ts`
Expected: FAIL (`Cannot find module './tabSync'`).

- [ ] **Step 3: Implement `storage.ts`, `tabSync.ts`, `browserEnv.ts`, and `diagnostics.ts`**

1. Update `src/utils/storage.ts`:
   - Export `SESSIONS_KEY`, `CUSTOM_SKILLS_KEY`, `ACTIVE_SESSION_KEY`, `TUNING_KEY`, `UI_PREFS_KEY`, `PROVIDER_KEYS_KEY`.
   - Change `saveProviderKeys(keys: ProviderKeys): boolean` to return `true` after `localStorage.setItem(...)` and `false` in `catch`.
   - Update `getDefaultTuning()` to use `DEFAULT_OPENROUTER_MODEL` (`"openrouter/free"`).
   - In `loadTuningConfig()`, if `parsed.openRouterModel` is in `RETIRED_OPENROUTER_MODELS`, substitute `DEFAULT_OPENROUTER_MODEL`.
   - Add `estimateLocalStorageBytes(): number` summing `(key.length + value.length) * 2` for `neural_deck_*` keys other than `PROVIDER_KEYS_KEY` (wrapped in `try/catch`, returning `0` on failure).
2. Create `src/utils/tabSync.ts`:
   - Implement `reconcileStorageEvent(key, newValue, currentSessions, currentCustomSkills)`:
     - Return `null` when `key` is unrecognized or `newValue` is `null` or invalid JSON.
     - On `SESSIONS_KEY`: wrap `JSON.parse(newValue)` through `validateAndParseBackup(JSON.stringify({ sessions: parsed }))` and `mergeBackupData(currentSessions, currentCustomSkills, incoming, "merge")` -> return `{ sessions: merged.sessions }`.
     - On `CUSTOM_SKILLS_KEY`: parse array; if empty (`[]`), return `{ customSkills: [] }` directly so deleting the last custom skill syncs cleanly; otherwise validate via `validateAndParseBackup(JSON.stringify({ customSkills: parsed }))` and return `{ customSkills: incoming.customSkills }`.
     - On `PROVIDER_KEYS_KEY`: parse object, trim string fields -> return `{ providerKeys: { geminiApiKey, openRouterApiKey } }`.
     - On `TUNING_KEY` and `UI_PREFS_KEY`: sanitize identically to `loadTuningConfig` / `loadUiPreferences` (including retired OpenRouter model fallback) -> return `{ tuning }` / `{ uiPrefs }`.
3. Create `src/utils/browserEnv.ts`:
   - `detectInAppBrowser(userAgent)`: check explicit markers (`Discord`, `WhatsApp`, `Instagram`, `FBAN|FBAV` -> `"Facebook"`, `Messenger`, `Line/`, `Snapchat`, `BytedanceWebview|TikTok` -> `"TikTok"`, `; wv)` -> `"an in-app browser"`), returning `null` otherwise.
   - `isMobileChromium(userAgent)`: `/android/i.test(userAgent) && /chrome|chromium|edga|brave/i.test(userAgent)`.
   - `isStandaloneDisplayMode()`: safe `typeof window === "undefined"` guard, then checks `window.matchMedia("(display-mode: standalone)").matches` or `(navigator as { standalone?: boolean }).standalone === true`.
4. Create `src/utils/diagnostics.ts`:
   - `redactSecrets(input)`: replace `/AIza[A-Za-z0-9_-]{8,}/g`, `/sk-or-[A-Za-z0-9_-]{8,}/g`, and `/(Bearer\s+)\S+/gi` with `[REDACTED]` (`$1[REDACTED]` for Bearer).
   - `buildDiagnosticsReport(input)`: emit a clean plain-text key/value block with `version: ${appVersion} (${buildSha})`, `platform`, `inAppBrowser`, `online`, `provider`, `activeModel`, `geminiKeySaved`, `openRouterKeySaved`, `sessions`, `storageApproxKb`, `storageFull`, and `lastError` (passed through `redactSecrets`).
5. Add `src/utils/storageAndSync.test.ts` to `"test"` in `package.json`.

- [ ] **Step 4: Run tests and type-check**

Run: `npm run lint; if ($LASTEXITCODE -eq 0) { npm test }`
Expected: PASS — all tests pass including `storageAndSync.test.ts`.

- [ ] **Step 5: Commit**

```powershell
git add src/utils/storage.ts src/utils/tabSync.ts src/utils/browserEnv.ts src/utils/diagnostics.ts src/utils/storageAndSync.test.ts package.json
git commit -m "feat(storage): add quota-safe key writes, cross-tab sync, browser env, and redacted diagnostics"
```

---

### Task 4: Unify `aiClient.ts` & Static PWA/BYOK Components (Remove OAuth, `DIRECT_PROVIDER_MODE`, and `PWAInstallButton`)

**Files:**
- Delete: `src/components/PWAInstallButton.tsx`, `src/hooks/usePWAInstall.ts`
- Modify: `src/ai/aiClient.ts:1-673`, `src/ai/aiClient.test.ts:1-49`, `src/platform/native.ts:1-9`, `src/components/OfflineIndicator.tsx:1-19`, `src/components/WorkstationRail.tsx:59-68`, `src/components/OptionsDialog.tsx:1-679`, `src/App.tsx:17-606,1789-1802,2067-2088,2239-2250,2331-2350`
- Test: `src/ai/aiClient.test.ts`

**Interfaces:**
- Consumes:
  - `runDirectChat`, `fetchOpenRouterCatalogDirect` from `src/ai/directProviders.ts`
  - `GEMINI_PRESETS`, `getGeminiPresetInfo`, `getKeyPrefixWarning`, `formatActiveEngineLabel` from `src/ai/modelConfig.ts`
  - `IS_NATIVE` from `src/platform/native.ts`
  - `detectInAppBrowser`, `isMobileChromium`, `isStandaloneDisplayMode` from `src/utils/browserEnv.ts`
  - `buildDiagnosticsReport` from `src/utils/diagnostics.ts`
  - `saveProviderKeys` (boolean return), `estimateLocalStorageBytes` from `src/utils/storage.ts`
- Produces:
  - From `src/ai/aiClient.ts` (no `DIRECT_PROVIDER_MODE`, no OAuth exports, `signal?: AbortSignal` replacing `openRouterSessionToken`):
    - `export async function fetchOpenRouterModels(): Promise<{ featured: OpenRouterModelInfo[]; models: OpenRouterModelInfo[]; live: boolean }>`
    - `export async function generateSeedIdeas(tuning, seedPrompt, sessionConstraints, initialSkill, graveyard, signal?: AbortSignal): Promise<IdeaCard[]>`
    - `export async function branchFromCard(tuning, parent, ancestorPath, existingChildTitles, sessionSeed, sessionConstraints, skill, graveyard, steeringNote?: string, signal?: AbortSignal): Promise<IdeaCard[]>`
    - `export async function mashupCards(tuning, selectedCards, sessionSeed, sessionConstraints, graveyard, signal?: AbortSignal): Promise<IdeaCard[]>`
    - `export async function sharpenSeedPrompt(tuning, rawSeed, sessionConstraints, graveyard, signal?: AbortSignal): Promise<string>`
    - `export async function synthesizeConvergenceBrief(tuning, format, starredCards, sessionSeed, sessionConstraints, graveyard, signal?: AbortSignal): Promise<SynthesizedBrief>`
  - Updated `OptionsDialogProps` in `src/components/OptionsDialog.tsx`:
    - Removes `directProviderMode`, `openRouterConnected`, `openRouterConnecting`, `onConnectOpenRouter`, `onDisconnectOpenRouter`
    - Adds `keySaveFailed: boolean`, `inAppBrowserName: string | null`, `buildLabel: string`, `onCopyDiagnostics: () => void`

- [ ] **Step 1: Add failing test in `src/ai/aiClient.test.ts` pinning unified direct transport and removed OAuth/proxy exports**

Append to `src/ai/aiClient.test.ts`:

```ts
import * as aiClient from "./aiClient";

test("aiClient exposes unified direct transport with zero proxy or OAuth exports", () => {
  const exported = aiClient as Record<string, unknown>;
  assert.equal("DIRECT_PROVIDER_MODE" in exported, false);
  assert.equal("fetchOpenRouterAuthUrl" in exported, false);
  assert.equal("disconnectOpenRouter" in exported, false);
  assert.equal(typeof aiClient.fetchOpenRouterModels, "function");
  assert.equal(typeof aiClient.generateSeedIdeas, "function");
});
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `npx tsx --test src/ai/aiClient.test.ts`
Expected: FAIL (`DIRECT_PROVIDER_MODE` still exported).

- [ ] **Step 3: Refactor `src/ai/aiClient.ts`, `src/platform/native.ts`, `OfflineIndicator.tsx`, `WorkstationRail.tsx`, `OptionsDialog.tsx`, and remove obsolete PWA prompt files**

1. Delete `src/components/PWAInstallButton.tsx` and `src/hooks/usePWAInstall.ts`.
2. Update `src/ai/aiClient.ts`:
   - Remove `IS_NATIVE` import, `DIRECT_PROVIDER_MODE`, `/api/ai/chat` branch, `fetchOpenRouterAuthUrl`, `disconnectOpenRouter`, and `/api/ai/models` branch.
   - Replace `callServerChat` with `callDirectChat({ tuning, systemPrompt, userPrompt, expectJson, signal })` calling `runDirectChat({ tuning, keys: loadProviderKeys(), systemPrompt, userPrompt, expectJson, signal })`.
   - Have `fetchOpenRouterModels()` directly return `fetchOpenRouterCatalogDirect()`.
   - Replace `openRouterSessionToken?: string | null` with `signal?: AbortSignal` across `generateSeedIdeas`, `branchFromCard`, `mashupCards`, `sharpenSeedPrompt`, and `synthesizeConvergenceBrief`.
3. Update `src/platform/native.ts:3-7` JSDoc comment so it describes Capacitor shell detection without referencing `server.ts`.
4. Update `src/components/OfflineIndicator.tsx:16` copy to: `"No internet connection — you can still edit this open deck, but AI calls require being online."`
5. Update `src/components/WorkstationRail.tsx:59-68`: derive `REASONING_OPTIONS` descriptions from `GEMINI_PRESETS` (so Fast mentions `Gemini 3.5 Flash-Lite`, Balanced `Gemini 4`, Deep `Gemini 4 (Deep)`).
6. Refactor `src/components/OptionsDialog.tsx`:
   - Remove `usePWAInstall`, OAuth props/UI, `PROVIDERS`, and `directProviderMode` prop; import `IS_NATIVE` from `../platform/native`, `getGeminiPresetInfo` & `getKeyPrefixWarning` from `../ai/modelConfig`, and `isMobileChromium` & `isStandaloneDisplayMode` from `../utils/browserEnv`.
   - In `ApiKeyField`:
     - Accept `provider: AiProvider`, `saveFailed: boolean`.
     - Badge text: when `saveFailed` show `"Save failed (storage full)"` in crimson; else `value ? "Key saved" : "No key"`.
     - Render inline amber warning when `getKeyPrefixWarning(provider, value)` is non-null.
     - Honest disclosure copy:
       - If `IS_NATIVE`: `"Saved in this app's storage on your phone (never in backups) and sent only to the provider."`
       - If `!IS_NATIVE`: `"Saved in this browser on this device (never in backups) and sent only to the provider. Avoid saving keys on shared computers, and consider setting a spend limit on your key."`
   - In the Gemini info box, render `getGeminiPresetInfo("balanced").label` and `getGeminiPresetInfo("fast").label` (`Gemini 4` and `Gemini 3.5 Flash-Lite`).
   - In OpenRouter Quick-Pick Models, display a compact `FREE` badge when `m.isFree` is true so friends immediately see `OpenRouter · Free Auto` needs no credits.
   - Gate the `"Install App (PWA)"` section strictly on `!IS_NATIVE`, showing:
     - In-app browser warning when `inAppBrowserName` is set (`"Opened inside ${inAppBrowserName}. Tap ⋮ → Open in Chrome so your saved keys stay in Chrome and you can install the app."`).
     - Standalone message when `isStandaloneDisplayMode()` is true (`"Installed and running as a standalone app. Updates load automatically when online."`).
     - Otherwise device-specific Chromium guidance using `isMobileChromium(navigator.userAgent)`: mobile (`"In Chrome, tap ⋮ → Install app (or Add to Home screen). Requires an internet connection."`) vs desktop (`"Click the Install icon in Chrome's address bar (or ⋮ → Cast, save, and share → Install page as app). Requires an internet connection."`).
   - Gate backup button label strictly on `IS_NATIVE` (`"Save JSON"` vs `"Download JSON"`), clarify backup copy (`"Transfer sessions & custom skills between devices (JSON backup; API keys are never included). Use Export in the top bar for readable Markdown."`), and update import preview note to explain Merge keeps local tuning/theme while Replace All restores sessions, custom skills, tuning, and theme without touching API keys.
   - Add a compact **Diagnostics** section at the bottom showing `Build ${buildLabel}` and a `"Copy Diagnostics"` button invoking `onCopyDiagnostics`.
7. Update `src/App.tsx`:
   - Remove `DIRECT_PROVIDER_MODE`, `disconnectOpenRouter`, `fetchOpenRouterAuthUrl`, `PWAInstallButton`, all OAuth state/refs/effects/handlers (`openRouterSessionToken`, `openRouterConnecting`, `oauthPopupRef`, `oauthExpectedOriginRef`, `oauthPollRef`, `handleConnectOpenRouter`, `handleDisconnectOpenRouter`).
   - Track `keySaveFailed` from `const ok = saveProviderKeys(next); setKeySaveFailed(!ok); if (!ok) setStorageFull(true);`.
   - Fix `modelsLoadedRef` latch (`App.tsx:479-490`): add `modelsLoadingRef` to prevent concurrent fetches, and only set `modelsLoadedRef.current = true` when `res.live === true`.
   - Remove `openRouterSessionToken` arguments from the 5 AI calls, update the unconfigured key banner (`App.tsx:2068`) to show whenever the active provider has no saved key (web + native), update the footer hint (`App.tsx:2239-2249`) to `formatActiveEngineLabel(tuning, providerKeys)`.
   - Compute `inAppBrowserName` (`!IS_NATIVE && typeof navigator !== "undefined" ? detectInAppBrowser(navigator.userAgent) : null`), `buildLabel` (`${__APP_VERSION__} (${__BUILD_SHA__})`), `lastError` state (`string | null`, initially `null`), and `handleCopyDiagnostics` using `buildDiagnosticsReport(...)` + `estimateLocalStorageBytes()` + `copyText(...)` (toasting `"Copied diagnostics (no API keys included)."`), and pass `keySaveFailed`, `inAppBrowserName`, `buildLabel`, and `onCopyDiagnostics={handleCopyDiagnostics}` to `OptionsDialog`.

- [ ] **Step 4: Run tests, type-check, and build**

Run: `npm run lint; if ($LASTEXITCODE -eq 0) { npm test }`
Expected: PASS — 0 TypeScript errors and all tests pass.

- [ ] **Step 5: Commit**

```powershell
git add -A
git commit -m "refactor: unify direct BYOK transport, static PWA install guidance, and Options UI"
```

---

### Task 5: Action-Gated Onboarding, Cancelable AI Requests, Cross-Tab Sync & Backup Reconciliation

**Files:**
- Modify: `src/utils/backupUtils.ts:403-477`, `src/utils/backupUtils.test.ts:164-192`, `src/components/DeckDialogs.tsx:627-653`, `src/components/WorkstationRail.tsx:22-41,362-375`, `src/App.tsx`
- Test: `src/utils/backupUtils.test.ts`

**Interfaces:**
- Consumes:
  - `isRequestCancelledError`, `isAuthOrBillingError` from `src/ai/directProviders.ts`
  - `reconcileStorageEvent` from `src/utils/tabSync.ts`
  - `redactSecrets` from `src/utils/diagnostics.ts`
- Produces:
  - From `src/utils/backupUtils.ts`:
    - `export function resolveImportedPreferences(currentTuning: DeckTuningConfig, currentUiPrefs: UiPreferences, incoming: ParsedBackupPayload, mode: BackupImportMode): { tuning: DeckTuningConfig; uiPrefs: UiPreferences }`
  - Updated `ErrorDialogProps` in `src/components/DeckDialogs.tsx`:
    - `error: { code: string; details: string; actionLabel?: string; onAction?: () => void } | null`
  - Updated `WorkstationRailProps` in `src/components/WorkstationRail.tsx`:
    - Optional `onCancelSynthesize?: () => void`

- [ ] **Step 1: Write failing tests for backup preference reconciliation in `src/utils/backupUtils.test.ts`**

Append to `src/utils/backupUtils.test.ts`:

```ts
import { resolveImportedPreferences } from "./backupUtils";
import type { DeckTuningConfig, UiPreferences } from "../types/deck";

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
      tuning: { reasoningPreset: "deep", divergence: "wild", globalContext: "Imported persona" },
      uiPrefs: { theme: "light", showGrid: false, compactCards: true },
    })
  );

  const merged = resolveImportedPreferences(currentTuning, currentPrefs, incoming, "merge");
  assert.deepEqual(merged.tuning, currentTuning);
  assert.deepEqual(merged.uiPrefs, currentPrefs);

  const replaced = resolveImportedPreferences(currentTuning, currentPrefs, incoming, "replace");
  assert.equal(replaced.tuning.provider, "gemini");
  assert.equal(replaced.tuning.reasoningPreset, "deep");
  assert.equal(replaced.tuning.divergence, "wild");
  assert.equal(replaced.tuning.globalContext, "Imported persona");
  assert.deepEqual(replaced.uiPrefs, { theme: "light", showGrid: false, compactCards: true });
});
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `npx tsx --test src/utils/backupUtils.test.ts`
Expected: FAIL (`resolveImportedPreferences` not exported).

- [ ] **Step 3: Implement `resolveImportedPreferences`, `ErrorDialog` action button, and `App.tsx` reliability & UX wiring**

1. In `src/utils/backupUtils.ts`: export `resolveImportedPreferences` returning `{ tuning: currentTuning, uiPrefs: currentUiPrefs }` in `"merge"` mode and `{ tuning: { ...currentTuning, ...incoming.tuning }, uiPrefs: { ...currentUiPrefs, ...incoming.uiPrefs } }` in `"replace"` mode.
2. In `src/components/DeckDialogs.tsx:628-652`: extend `ErrorDialogProps["error"]` with optional `actionLabel?: string; onAction?: () => void;` and render the action button next to `"Dismiss"` when provided.
3. In `src/components/WorkstationRail.tsx:22-41,362-375`: add optional `onCancelSynthesize?: () => void` to `WorkstationRailProps`; when `isSynthesizing` is true and `onCancelSynthesize` is passed, render a `"Cancel"` button alongside `"Synthesizing Brief..."` so mobile users inside the Shortlist bottom sheet can cancel without closing the drawer.
4. In `src/App.tsx`:
   - **Action-gated onboarding & mobile visibility:**
     - Add `activeProviderHasKey` boolean and `ensureActiveProviderKey(): boolean`: when false, open `setOptionsOpen(true)`, show toast `"Add a free Gemini key or OpenRouter key in Options to start generating ideas."`, and return `false`. Call at the top of `sparkRootIdeas`, `handleSharpenSeed`, `branchCardWithSkill`, `executeMashup`, and `handleSynthesizeBrief`.
     - On the header Options button (`App.tsx:1793-1801`), render an unmistakable amber dot/indicator and `aria-label="Open Deck Options — API key needed"` whenever `!activeProviderHasKey` so narrow mobile screens clearly flag setup.
     - Add a dismissible in-app browser banner (when `!IS_NATIVE && inAppBrowserName && !inAppBannerDismissed`) right beneath the header telling friends: `"Opened in ${inAppBrowserName} — tap ⋮ → Open in Chrome to install the app and keep your saved keys."`
   - **Cancelable AI requests & smart error handling:**
     - Add `aiAbortRef = useRef<AbortController | null>(null)` and abort `aiAbortRef.current` in the unmount cleanup effect.
     - Helper `beginAiRequest(): AbortSignal` creates a fresh `AbortController`, stores it in `aiAbortRef.current`, and returns its `signal`; helper `cancelActiveAiRequest()` aborts `aiAbortRef.current` and clears the ref.
     - Pass `signal` into all 5 AI client calls (`generateSeedIdeas`, `sharpenSeedPrompt`, `branchFromCard`, `mashupCards`, `synthesizeConvergenceBrief`), clearing `aiAbortRef.current` in `finally`.
     - In every AI `catch (err)`: if `isRequestCancelledError(err)`, call `showToast("AI request cancelled.")` without setting `lastError` or opening `ErrorDialog`; otherwise redact via `redactSecrets(details)`, save to `lastError`, and open `ErrorDialog` with `{ code, details, ...(isAuthOrBillingError(details) ? { actionLabel: "Open AI Setup", onAction: () => { setErrorDialog(null); setOptionsOpen(true); } } : {}) }`.
     - Derive `activeAiStatus = loadingMessage ?? (isSharpening ? "Sharpening seed prompt..." : isSynthesizing ? "Synthesizing decision brief..." : null)` and render the active AI banner (`App.tsx:1920-1931`) with a `"Cancel"` button calling `cancelActiveAiRequest()` whenever `activeAiStatus` is non-null; also pass `onCancelSynthesize={cancelActiveAiRequest}` to `WorkstationRail`.
   - **Cross-tab `"storage"` synchronization:**
     - Add a `useEffect` listening to `window.addEventListener("storage", ...)` (skipping when `IS_NATIVE`). Read latest `sessions` and custom skills via refs, call `reconcileStorageEvent(e.key, e.newValue, currentSessions, currentCustomSkills)`, and apply any returned `sessions`, `customSkills`, `providerKeys`, `tuning`, or `uiPrefs` patches without writing back to `localStorage` (preventing write loops).
   - **Backup import reconciliation:**
     - In `handleImportBackupJson`, call `resolveImportedPreferences(tuning, uiPrefs, payload, mode)`. When `mode === "replace"`, update `tuning` + `saveTuningConfig(...)` and `uiPrefs` + `saveUiPreferences(...)`.

- [ ] **Step 4: Run tests and type-check**

Run: `npm run lint; if ($LASTEXITCODE -eq 0) { npm test }`
Expected: PASS — 0 TypeScript errors and all unit tests pass.

- [ ] **Step 5: Commit**

```powershell
git add src/utils/backupUtils.ts src/utils/backupUtils.test.ts src/components/DeckDialogs.tsx src/components/WorkstationRail.tsx src/App.tsx
git commit -m "feat(ux): add action-gated onboarding, cancelable AI calls, cross-tab sync, and backup pref restore"
```

---

### Task 6: Reconcile Documentation & Run Full Production Bundle / Parity Verification

**Files:**
- Modify: `README.md:30-233`, `docs/CODE_REVIEW.md:1-80`

**Interfaces:**
- Consumes: Finalized build scripts (`dev`, `build`, `preview`, `lint`, `test`, `android:sync`, `android:apk`) and `dist/` output from Tasks 1–5
- Produces: Accurate repository documentation and a verified `dist/` bundle ready for Cloudflare Pages deployment and Android APK build

- [ ] **Step 1: Update `README.md` to reflect the zero-server static PWA & BYOK architecture**

1. Remove all references to Express, `server.ts`, `.env` / `.env.example`, OpenRouter OAuth PKCE, `vite-plugin-pwa`, `npm start`, and `"offline-first"` / cold-start offline launching.
2. Document the unified direct BYOK setup (Gemini API key from `aistudio.google.com/apikey`, OpenRouter API key from `openrouter.ai/keys` with `openrouter/free` default), Cloudflare Pages deployment (`npm ci && npm run build` -> `dist/`, free `*.pages.dev`, `public/_headers` strict CSP + `no-cache` HTML), and Chrome desktop/mobile PWA install steps (`⋮ -> Install app`).
3. Update Useful Scripts table (`dev`, `build`, `preview`, `lint`, `test`, `android:sync`, `android:apk`) and list all 5 test files accurately.
4. Fix `README.md:233` to remove the false `"there is no backup import yet"` warning and explain JSON backup export + Merge / Replace restore in **Options → Local Data Backup & Restore**.

- [ ] **Step 2: Reconcile `docs/CODE_REVIEW.md`**

Update status markers in `docs/CODE_REVIEW.md` for all findings resolved by this work (`#1` backup import, `#2` `server.ts` open proxy retired, `#3` OAuth `postMessage` retired, `#4` storage quota surfacing including `saveProviderKeys`, multi-tab `"storage"` sync, AI request cancellation, `bun.lock` & `dev-dist/` hygiene, verified Gemini 3.5 Flash-Lite / Gemini 4 model IDs, and README accuracy).

- [ ] **Step 3: Run full automated verification suite and assert built `dist/` contract**

Run in PowerShell:

```powershell
npm run lint; if ($LASTEXITCODE -ne 0) { exit 1 }
npm test; if ($LASTEXITCODE -ne 0) { exit 1 }
npm run build; if ($LASTEXITCODE -ne 0) { exit 1 }

# Verify dist/ Cloudflare Pages + Android APK contract:
$mustExist = @("dist/index.html", "dist/manifest.webmanifest", "dist/_headers", "dist/theme-init.js", "dist/pwa-192x192.png", "dist/pwa-512x512.png", "dist/pwa-maskable-512x512.png")
foreach ($p in $mustExist) { if (-not (Test-Path $p)) { throw "Missing required dist asset: $p" } }

$forbidden = Get-ChildItem -Path dist -Recurse -File | Where-Object { $_.Name -match '^(sw|registerSW|workbox-.*)\.js$' }
if ($forbidden) { throw "Forbidden service worker artifact found in dist/: $($forbidden.Name -join ', ')" }

$builtHtml = Get-Content -Raw dist/index.html
if ($builtHtml -match '<script(?![^>]*\bsrc=)[^>]*>') { throw "Inline script detected in dist/index.html (violates script-src 'self' CSP)" }
Write-Host "ALL AUTOMATED DIST CHECKS PASSED" -ForegroundColor Green
```

Expected: PASS — `tsc --noEmit` exits 0, all 5 Node test files pass, `vite build` succeeds, `dist/` contains all required static PWA + header assets, zero SW/Workbox files exist in `dist/`, and `dist/index.html` has zero inline `<script>` tags.

- [ ] **Step 4: Manual Deploy & Platform Parity Verification Checklist (Run after Cloudflare Pages connection & on Android toolchain machine)**

- **Cloudflare Pages deploy:** Connect GitHub repo in Cloudflare Pages with Build command `npm ci && npm run build`, Output directory `dist`, Root `/`. Verify response headers on `/` and `/manifest.webmanifest` return `Content-Security-Policy` (`script-src 'self'`) and `Cache-Control: no-cache`, and `/assets/*` returns `immutable`.
- **Desktop Chromium:** Open `https://<project>.pages.dev/`, confirm DevTools Console has zero CSP errors and Application → Service Workers shows 0 registrations, verify light mode reload has zero dark flash, click Spark with no key (jumps straight to Options), paste Gemini key, spark + cancel mid-flight + spark again, open two tabs and confirm session edit syncs, install via Chrome address bar icon.
- **Mobile Chromium:** Open link inside Discord/WhatsApp to verify the `"Open in Chrome"` banner appears; open in Chrome, tap `⋮ → Install app`, launch standalone PWA, confirm key persists across restart and `"Copy Diagnostics"` excludes raw keys.
- **Android APK parity:** Run `npm run android:apk` on the machine with Android SDK + JDK; confirm `apk/neural-deck-<version>-debug.apk` builds cleanly from the same `dist/`, `"Install App (PWA)"` is hidden on Android, `"Save JSON"` opens Android Share sheet, and Gemini/OpenRouter BYOK calls succeed.

- [ ] **Step 5: Commit**

```powershell
git add README.md docs/CODE_REVIEW.md
git commit -m "docs: reconcile README and CODE_REVIEW for zero-server static PWA"
```
