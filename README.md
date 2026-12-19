<div align="center">

<img src="docs/media/banner.png" alt="NEURAL//DECK — Pixel-art cyber-deck for AI-assisted brainstorming" width="100%" />

<h3>Turn one spark into a hundred paths.<br/>Fuse the best. Bury the clichés.</h3>

<p>
  <strong>A pixel-art cyber-deck web &amp; Android application for non-linear, AI-assisted brainstorming.</strong>
</p>

<p>
  <img src="https://img.shields.io/badge/React-19-00F0FF?style=flat-square&logo=react&logoColor=080A12" alt="React 19" />
  <img src="https://img.shields.io/badge/TypeScript-5.8-38BDF8?style=flat-square&logo=typescript&logoColor=080A12" alt="TypeScript" />
  <img src="https://img.shields.io/badge/Tailwind_CSS-v4-39FF88?style=flat-square&logo=tailwindcss&logoColor=080A12" alt="Tailwind CSS v4" />
  <img src="https://img.shields.io/badge/AI-Gemini_%26_OpenRouter-FF2E93?style=flat-square" alt="Gemini and OpenRouter" />
  <img src="https://img.shields.io/badge/Platform-Web_PWA_%2B_Android_APK-FFB800?style=flat-square" alt="Web PWA and Android APK" />
</p>

<p>
  <a href="#why-neuraldeck">Why Neural Deck?</a> •
  <a href="#visual-tour">Visual Tour</a> •
  <a href="#how-it-works">How It Works</a> •
  <a href="#creative-skill-cartridges">Skills Deck</a> •
  <a href="#development">Development</a> •
  <a href="#android-app-apk">Android APK</a>
</p>

</div>

---

## Why NEURAL//DECK?

Most AI brainstorming happens inside a **linear chat scroll**. Good tangents get buried fifty messages up, every follow-up drifts back toward generic clichés, and turning a messy transcript into a concrete decision takes manual copy-pasting.

**NEURAL//DECK** replaces the chat box with a **branching cyber-deck workstation** (built in React, TypeScript, and Tailwind CSS from the original Android app):

- **Think in trees, not threads** — Spark root concept cartridges from a seed prompt, then branch any promising card into child subtrees connected by 90-degree neon circuit rails.
- **Steer with structured thinking frameworks** — Slot built-in lateral-thinking cartridges (`10X_DIVERGE`, `SCAMPER`, `1ST_PRINC`, `PRE_MORTEM`, and more) or forge your own custom skills.
- **Fuse unexpected hybrids** — Arm 2 or more cards in the **Splice Chamber** to collide separate branches into emergent concepts with tracked parent lineage.
- **Teach the AI what you hate** — Banish weak ideas into the **Idea Graveyard** with anti-pattern rules (`TOO_CLICHE`, `OUT_OF_SCOPE`, `WRONG_VIBE`, `DEAD_END`). Active rules become **negative memory** injected into every future AI prompt.
- **Converge to a shippable plan** — Star finalists, score them on Impact vs. Effort, and synthesize a ready-to-build `48h MVP`, `1-Page Spec`, or `Tradeoffs` brief.

---

## Visual Tour

### Midnight Cyber-Deck (Dark Mode) — Branching Tree & Convergence Shortlist

Spark concepts from the bottom Seed Dock, branch any card along neon circuit rails, and rate starred finalists in the right-hand **Convergence Shortlist** to auto-classify them (`Quick Win`, `Big Bet`, `Incremental`, `Reconsider`) before synthesizing an action brief.

<img src="docs/media/preview-dark.png" alt="NEURAL//DECK Dark Mode showing branching idea tree, neon circuit rails, and Convergence Shortlist" width="100%" />

---

### Daylight Technical Blueprint (Light Mode) — Splice Chamber & Idea Graveyard

Switch seamlessly to **Light Mode**, select multiple cartridges with `+ Splice` to fuse hybrid ideas, and manage banished concepts in the **Idea Graveyard** where active anti-pattern rules keep future generations sharp and cliché-free.

<img src="docs/media/preview-light.png" alt="NEURAL//DECK Light Mode showing Splice Chamber armed with two cartridges and Idea Graveyard negative memory rules" width="100%" />

---

### Creative Skill Cartridges

Arm the deck—or branch a single card—with any of the 8 built-in thinking frameworks, add optional per-branch steering notes, or forge custom cartridges tailored to your domain.

<img src="docs/media/preview-skills.png" alt="Creative Skill Cartridges modal displaying all 8 built-in thinking frameworks" width="100%" />

---

### Mobile PWA & Native Android App

<table>
  <tr>
    <td width="300" valign="top">
      <img src="docs/media/preview-mobile.png" alt="NEURAL//DECK mobile layout on Android and PWA" width="280" />
    </td>
    <td valign="top">
      <h4>Installable Static PWA &amp; Native Android App</h4>
      <p>
        NEURAL//DECK adapts cleanly to phones as a zero-server <strong>Chromium Progressive Web App (PWA)</strong> and ships as a native <strong>Android APK</strong> via Capacitor from the exact same <code>dist/</code> bundle.
      </p>
      <ul>
        <li><strong>Local device persistence:</strong> Sessions, starred finalists, custom skills, graveyard guardrails, and theme preferences live in <code>localStorage</code> and sync across open browser tabs. An internet connection is required to launch the web PWA and run AI calls.</li>
        <li><strong>Touch-ready workstation:</strong> Quick-access header counters jump straight to your Shortlist and Graveyard sheets, with hardware back-button support on Android.</li>
        <li><strong>Portable exports &amp; JSON restore:</strong> Export full indented Markdown trees or JSON backups (opening the native share sheet on Android), and restore backups anytime via <strong>Merge</strong> or <strong>Replace All</strong> in Options.</li>
        <li><strong>Unified direct BYOK:</strong> Both the web PWA and Android APK call Gemini or OpenRouter directly from your device using API keys stored only in local storage (never included in JSON backups or Diagnostics).</li>
      </ul>
    </td>
  </tr>
</table>

---

## How It Works

```mermaid
flowchart LR
    Seed["Seed Prompt<br/>(+ 1-Click Sharpener)"] --> Spark["Spark Root<br/>Cartridges"]
    Spark --> Tree["Branching Idea Tree"]
    Skills["Creative Skill<br/>Cartridges"] --> Tree
    Tree -->|"Branch with Skill<br/>or Manual Card"| Tree
    Tree -->|"+ Splice 2+ Cards"| Splice["Hybrid Concept<br/>(Tracked Lineage)"]
    Splice --> Tree
    Tree -->|"Banish Bad Ideas"| Grave["Idea Graveyard<br/>(Negative Memory)"]
    Grave -.->|"Injected Anti-Pattern<br/>Guardrails"| Spark
    Grave -.->|"Injected Anti-Pattern<br/>Guardrails"| Tree
    Tree -->|"Star Finalists"| Shortlist["Convergence Shortlist<br/>(Impact / Effort Matrix)"]
    Shortlist --> Brief["Synthesize Brief<br/>48h MVP · 1-Page Spec · Tradeoffs"]
```

1. **Sharpen & Spark**: Drop a rough prompt into the Seed Dock (or hit **Sharpen Seed** to tighten it into a crisp brief with 1-click `Revert`), then click **SPARK IDEAS** to generate root concept cartridges.
2. **Branch & Steer**: Click **Branch** on any card using your armed skill—or pick a different skill and add a steering note—to grow child nodes along 90-degree circuit rails. You can also author manual root/child cards and edit any card inline.
3. **Splice**: Toggle `+ Splice` on 2 or more cards across different branches and fuse them into emergent hybrid concepts that remember their parent lineage.
4. **Bury the Clichés**: Banish weak cards (and their subtrees) to the **Idea Graveyard** with a reason tag (`TOO_CLICHE`, `OUT_OF_SCOPE`, `WRONG_VIBE`, `DEAD_END`) and a custom rule. Every active rule is injected as negative memory into subsequent AI calls; you can mute rules, revive branches, or purge entries anytime.
5. **Converge & Ship**: Star your strongest contenders, rate them `1–5` on **Impact** and **Effort** in the Shortlist, and synthesize a structured **48h MVP**, **1-Page Spec**, or **Tradeoffs** decision brief.

---

## Creative Skill Cartridges

| Cartridge | Name | Mental Model |
| :--- | :--- | :--- |
| `[10X_DIVERGE]` | **Diverge 10x** | Break incrementalism with bold, non-obvious lateral leaps across mechanisms, audiences, or business models. |
| `[SCAMPER]` | **SCAMPER Matrix** | Mutate ideas with Substitute, Combine, Adapt, Modify, Eliminate, and Reverse operators. |
| `[1ST_PRINC]` | **First Principles** | Strip away legacy assumptions down to fundamental truths and rebuild cleaner solutions from scratch. |
| `[PRE_MORTEM]` | **Devil's Advocate** | Simulate catastrophic failure 12 months out and propose hardened counter-architectures. |
| `[INVERT]` | **Inversion Flip** | Charlie Munger–style inversion: guarantee failure first, then flip every lever upside down. |
| `[ANALOGY]` | **Cross-Domain Bio/Game** | Transfer proven mechanics from roguelikes, mycelial networks, aviation checklists, or markets. |
| `[6_HATS]` | **Six Hats Synthesis** | Combine De Bono's perspectives into an optimistic breakthrough, a data/system play, and a tactical pivot. |
| `[48H_MVP]` | **48h Prototype Spec** | Slice concepts into razor-thin weekend builds with Wizard-of-Oz shortcuts and falsifiable validation signals. |

Need a specialized lens (e.g., *Regulatory Stress-Test*, *Hardware BOM Minifier*, or *Viral Hook Generator*)? Open the Skills Deck and click **+ Forge Skill** to save reusable custom cartridges.

---

## Full Feature Breakdown

- **Branching Idea Tree**: Spark root concept cartridges from a seed prompt, branch any card into child nodes with 90-degree neon circuit rails (or add your own manual root/child cards), collapse/expand subtrees, edit cards inline, star finalists, and filter by `All`, `★ Starred`, `Roots`, live search, or clickable `#TAG` pills.
- **Creative Skills Deck**: Arm the deck or branch specific cards using the 8 built-in thinking cartridges or forge/delete custom skills, with optional per-branch steering notes.
- **Multi-Select Splice / Mashup**: Arm 2 or more cards with `+ Splice` and fuse them into emergent hybrid concepts with tracked parent lineage.
- **Convergence Shortlist & Decision Briefs**: Rate starred finalists on Impact and Effort (auto-classified into `Quick Win`, `Big Bet`, `Incremental`, or `Reconsider`) and synthesize a `48h MVP`, `1-Page Spec`, or `Tradeoffs` decision brief.
- **Anti-Pattern Idea Graveyard**: Banish cards (and their subtrees) with reason tags (`TOO_CLICHE`, `OUT_OF_SCOPE`, `WRONG_VIBE`, `DEAD_END`) or custom rules to inject negative memory into future AI prompts; toggle rules (`Mute Rule` / `Enable Rule`), revive branches, or purge entries.
- **1-Click Inline Seed Sharpener**: Tighten rough seed ideas into crisp creative briefs with single-click `Revert` back to the prior draft.
- **Direct Gemini & OpenRouter BYOK**: Both web PWA and Android builds call Gemini (`@google/genai`: `Fast` via `gemini-3.5-flash-lite`, `Balanced` and `Deep` via `gemini-4-hydrogen`) or OpenRouter (`openrouter/free` default plus the live model catalog) directly from the client using your own API key (`Grounded` / `Balanced` / `Wild` divergence styles, session/global context constraints, and one-click mid-flight AI cancellation).
- **Dark/Light Themes, Static PWA & Backup Restore**: Switch between Dark (*Midnight Cyber-Deck*) and Light (*Daylight Technical Blueprint*) modes with zero dark flash on reload, install as a Chromium PWA or Android APK, sync edits across open tabs, export Markdown trees, and export/import JSON backups (`Merge (Safe)` or `Replace All`) in **Options → Local Data Backup & Restore**.

---

## Development

### Prerequisites

- **Node.js 22+** (or modern Node with npm)
- A **Gemini API key** (<https://aistudio.google.com/apikey>) and/or an **OpenRouter API key** (<https://openrouter.ai/keys>) for AI generation (no backend server or `.env` file is needed)

### Quick Start

1. **Install dependencies:**

   ```bash
   npm install
   ```

2. **Run the development server:**

   ```bash
   npm run dev
   ```

   Open the local Vite URL printed in the terminal (default `http://localhost:5173`).

3. **Configure your API key (BYOK):**

   Click **Options** (`⚙`) → **AI Engine & Model Selection**, choose **Gemini** (`AIza...`) or **OpenRouter** (`sk-or-v1-...`, which defaults to `openrouter/free`), and paste your key. Keys are stored only in your device's `localStorage`, excluded from JSON backups, and redacted in **Copy Diagnostics**.

### Useful Scripts

| Command | Purpose |
| :--- | :--- |
| `npm run dev` | Start Vite development server |
| `npm run build` | Build production static bundle to `dist/` |
| `npm run preview` | Preview the production `dist/` bundle locally |
| `npm run lint` | Run TypeScript type-checking (`tsc --noEmit`) |
| `npm test` | Run all 6 unit test files via `tsx --test` |
| `npm run android:sync` | Build `dist/` and sync into the Capacitor Android project |
| `npm run android:apk` | Build debug APK to `apk/neural-deck-<version>-debug.apk` |

`npm test` runs all 6 test suites:

1. `src/utils/treeUtils.test.ts`
2. `src/ai/aiClient.test.ts`
3. `src/utils/backupUtils.test.ts`
4. `src/utils/staticAssets.test.ts`
5. `src/ai/directProviders.test.ts`
6. `src/utils/storageAndSync.test.ts`

### Cloudflare Pages Deployment & Chromium PWA Install

NEURAL//DECK deploys as a zero-server static site on **Cloudflare Pages** (free `*.pages.dev` hosting) with no service worker:

- **Build settings:** Build command `npm ci && npm run build`, Build output directory `dist`, Root directory `/`.
- **Headers & CSP (`public/_headers`):** Enforces a strict `Content-Security-Policy` (`script-src 'self'`, `connect-src 'self' https://generativelanguage.googleapis.com https://openrouter.ai`, `frame-ancestors 'none'`), `Cache-Control: no-cache` on `/`, `/index.html`, `/manifest.webmanifest`, and `/theme-init.js`, and `public, max-age=31536000, immutable` on `/assets/*`.
- **Install on Desktop Chrome:** Open your deployed `*.pages.dev` URL while online and click the **Install** icon in Chrome's address bar (or `⋮ → Cast, save, and share → Install page as app`).
- **Install on Mobile Chrome (Android):** Open the site in Chrome (if opened inside an in-app browser like Discord or WhatsApp, tap `⋮ → Open in Chrome` first so your saved keys stay in Chrome), then tap `⋮ → Install app` (or `Add to Home screen`).

### Architecture at a Glance

- **Frontend (`src/`)**: React 19 + TypeScript + Tailwind CSS v4 zero-server static Chromium PWA (`public/manifest.webmanifest`, `public/_headers`, `public/theme-init.js`, zero service worker) with `localStorage` persistence, cross-tab `storage` synchronization (`src/utils/tabSync.ts`), and JSON backup export/restore (`src/utils/backupUtils.ts`).
- **Direct AI Transport (`src/ai/`)**: Unified client-side BYOK layer calling Gemini (`@google/genai`) and OpenRouter (`https://openrouter.ai`) directly from browser or device with `AbortController` cancellation, secret redaction, and centralized model presets (`src/ai/modelConfig.ts`, `src/ai/openRouterCatalog.ts`).
- **Native Mobile (`android/`, `src/platform/`)**: Capacitor 8 Android wrapper sharing the exact same `dist/` bundle, adding native Clipboard/Filesystem/Share exports and hardware back-button handling.

---

## Android App (APK)

The same `dist/` bundle ships as a native Android app via [Capacitor](https://capacitorjs.com) (`android/`, `capacitor.config.ts`).
Like the web PWA, the Android app talks to AI providers **directly** using your own API key:

- **Gemini** — paste a key from <https://aistudio.google.com/apikey> in **Options → AI Engine & Model Selection**.
- **OpenRouter** — paste a key from <https://openrouter.ai/keys> (defaults to `openrouter/free`, or pick any model from the catalog).

Keys are kept in the app's private storage (never in JSON backups, Markdown exports, or **Copy Diagnostics**) and sent only to the provider you pick. Like the rest of the app's data, they can be included in Android's encrypted device backup if you have it enabled (`android:allowBackup="true"`).
In the app, Markdown/JSON exports open the Android share sheet so you can save them to Files or Drive, and the back button closes the topmost dialog.

### Build the APK

Requires Node, the Android SDK, and a JDK (Android Studio's bundled JBR works; Gradle auto-downloads the JDK 21 toolchain the plugins need).

```powershell
npm install
npm run android:apk   # vite build → cap sync → gradlew assembleDebug → apk/neural-deck-<version>-debug.apk
```

To iterate in Android Studio instead: `npm run android:sync`, then open `android/`.

### Install on a Phone

Copy `apk/neural-deck-<version>-debug.apk` to the phone and open it (allow "Install unknown apps" for your file manager when prompted), or with USB debugging on: `adb install -r apk/neural-deck-<version>-debug.apk`.
Updates must be signed with the same key: debug builds use this machine's `~/.android/debug.keystore`, so always build updates on the same machine. Installing a build signed with a different key requires uninstalling first, which clears local app storage — export a JSON backup first via **Options → Local Data Backup & Restore** (**Save JSON** on Android, **Download JSON** on web), then restore it afterward with **Import JSON** using **Merge (Safe)** (keeps existing sessions, tuning, and theme while adding/updating newer matching IDs) or **Replace All** (restores sessions, custom skills, tuning, and theme; API keys are never included and must be re-entered after a clean reinstall).
