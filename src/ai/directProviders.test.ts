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
  assert.equal(
    formatActiveEngineLabel(
      { ...baseTuning, provider: "openrouter", openRouterModel: "google/gemini-2.5-flash" },
      { geminiApiKey: "", openRouterApiKey: "sk-or-v1-test123" }
    ),
    "OpenRouter · Free Auto · balanced"
  );
  assert.equal(
    formatActiveEngineLabel(
      { ...baseTuning, provider: "openrouter", openRouterModel: "" },
      { geminiApiKey: "", openRouterApiKey: "sk-or-v1-test123" }
    ),
    "OpenRouter · Free Auto · balanced"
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

  // Word-boundary status checks must not misclassify embedded digits (e.g. request_id=940281, 14290ms)
  const reqIdMsg = formatProviderError(new Error("Upstream failure request_id=940281"), "openrouter");
  assert.equal(reqIdMsg, "Upstream failure request_id=940281");
  assert.doesNotMatch(reqIdMsg, /credits|HTTP 402/i);

  const latencyMsg = formatProviderError(new Error("Gateway hiccup after 14290ms"), "gemini");
  assert.equal(latencyMsg, "Gateway hiccup after 14290ms");
  assert.doesNotMatch(latencyMsg, /rate limit|HTTP 429/i);
  assert.equal(isRetryableError(new Error("UNAVAILABLE after 14290ms")), true);
  assert.equal(isRetryableError(new Error("Failed with code 95031")), false);

  const unknownProvAuth = formatProviderError(new Error("HTTP 401 Unauthorized"));
  assert.match(unknownProvAuth, /Invalid or unauthorized AI provider API key/);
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

test("timeouts and provider aborted errors are NOT misclassified as AiRequestCancelledError", async (t) => {
  // Provider error containing 'aborted'
  const abortedMsgErr = new Error("Request aborted by server");
  assert.equal(isRequestCancelledError(abortedMsgErr), false);

  const timeoutErr = new DOMException("The operation timed out", "TimeoutError");
  assert.equal(isRequestCancelledError(timeoutErr), false);

  // Cancellation during retry backoff cancels immediately
  const originalFetch = globalThis.fetch;
  let attempts = 0;
  const controller = new AbortController();
  globalThis.fetch = (async () => {
    attempts += 1;
    if (attempts === 1) {
      // Trigger abort while it's in retry backoff
      setTimeout(() => controller.abort(), 20);
      return new Response("Service Unavailable", { status: 503 });
    }
    return new Response(JSON.stringify({ choices: [{ message: { content: "ok" } }] }), { status: 200 });
  }) as typeof fetch;
  t.after(() => {
    globalThis.fetch = originalFetch;
  });

  const pending = runDirectChat({
    tuning: baseTuning,
    keys: { geminiApiKey: "", openRouterApiKey: "sk-or-v1-test123" },
    systemPrompt: "sys",
    userPrompt: "hello",
    expectJson: false,
    signal: controller.signal,
  });

  await assert.rejects(pending, (err: unknown) => {
    assert.ok(err instanceof AiRequestCancelledError);
    assert.equal(isRequestCancelledError(err), true);
    return true;
  });
  assert.equal(attempts, 1);
});

test("redactSecrets fully redacts Bearer tokens with +, /, =, and url-safe chars", () => {
  const errMsg = formatProviderError(
    new Error("Authorization failed: Bearer ya29.a0AfH6_bA+xyz/123== and Bearer token:xyz%20~val"),
    "openrouter"
  );
  assert.doesNotMatch(errMsg, /ya29|xyz|123/);
  assert.match(errMsg, /Bearer \[REDACTED\]/);
});

test("Gemini HTTP 400 JSON error with API_KEY_INVALID maps to Options > AI Engine guidance", () => {
  const geminiError = new Error(
    JSON.stringify({
      error: {
        code: 400,
        message: "API key not valid. Please pass a valid API key.",
        status: "INVALID_ARGUMENT",
        details: [{ reason: "API_KEY_INVALID" }],
      },
    })
  );

  const formatted = formatProviderError(geminiError, "gemini");
  assert.match(formatted, /Options > AI Engine/i);
  assert.match(formatted, /Invalid or unauthorized Gemini API key/i);
  assert.equal(isAuthOrBillingError(formatted), true);
  assert.equal(isAuthOrBillingError(geminiError.message), true);
});

test("formatProviderError handles raw rate limit message and is idempotent on already formatted messages", () => {
  const rawRate = formatProviderError(new Error("HTTP 429: Rate limit reached for model"), "openrouter");
  assert.match(rawRate, /AI provider rate limit reached/i);

  const twice = formatProviderError(new Error(rawRate), "openrouter");
  assert.equal(twice, rawRate);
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

test("TimeoutError or non-user AbortError during OpenRouter resp.text() rejects as timeout, not cancellation", async (t) => {
  const originalFetch = globalThis.fetch;
  t.after(() => {
    globalThis.fetch = originalFetch;
  });

  // Non-user AbortError passed directly to formatProviderError must not be rewritten to "Request was cancelled"
  assert.notEqual(
    formatProviderError(new DOMException("Aborted by transport", "AbortError"), "openrouter"),
    "Request was cancelled"
  );

  for (const bodyErr of [
    new DOMException("Body stream timed out", "TimeoutError"),
    new DOMException("Body stream aborted", "AbortError"),
  ]) {
    globalThis.fetch = (async () =>
      ({
        ok: true,
        status: 200,
        text: async () => {
          throw bodyErr;
        },
      }) as unknown as Response) as typeof fetch;

    const controller = new AbortController();
    await assert.rejects(
      runDirectChat({
        tuning: baseTuning,
        keys: { geminiApiKey: "", openRouterApiKey: "sk-or-v1-test123" },
        systemPrompt: "sys",
        userPrompt: "hello",
        expectJson: false,
        signal: controller.signal,
      }),
      (err: unknown) => {
        assert.ok(err instanceof Error);
        assert.equal(err instanceof AiRequestCancelledError, false);
        assert.equal(isRequestCancelledError(err), false);
        assert.match(err.message, /Request timed out after \d+s\./);
        return true;
      }
    );
  }
});
