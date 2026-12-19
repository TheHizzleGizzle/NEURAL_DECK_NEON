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
