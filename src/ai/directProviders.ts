/**
 * Direct-to-provider AI transport used across the static PWA and native APK.
 *
 * Calls Gemini and OpenRouter directly from the browser / WebView using the
 * user's BYOK API keys with zero backend server.
 */
import { GoogleGenAI, ThinkingLevel } from "@google/genai";
import type {
  AiProvider,
  DeckTuningConfig,
  OpenRouterModelInfo,
  ProviderKeys,
  ReasoningPreset,
} from "../types/deck";
import { getGeminiPresetInfo } from "./modelConfig";
import {
  buildOpenRouterCatalog,
  DEFAULT_OPENROUTER_MODEL,
  FEATURED_OPENROUTER_MODELS,
  OPENROUTER_MODEL_ID_RE,
  RETIRED_OPENROUTER_MODELS,
} from "./openRouterCatalog";

const REQUEST_TIMEOUT_MS = 150_000; // deep-thinking calls can be slow on mobile networks
const CATALOG_TIMEOUT_MS = 8_000;

export class AiRequestCancelledError extends Error {
  constructor(message = "Request was cancelled") {
    super(message);
    this.name = "AiRequestCancelledError";
  }
}

export function isRequestCancelledError(err: unknown): boolean {
  if (err instanceof AiRequestCancelledError) return true;
  if (err instanceof DOMException && err.name === "AbortError") return true;
  if (err instanceof Error) {
    return (
      err.name === "AiRequestCancelledError" ||
      err.name === "AbortError" ||
      err.message === "Request was cancelled"
    );
  }
  return false;
}

export function isAuthOrBillingError(message: string): boolean {
  const lower = message.toLowerCase();
  return (
    lower.includes("invalid api key") ||
    lower.includes("api key not valid") ||
    lower.includes("api key expired") ||
    lower.includes("options > ai engine") ||
    lower.includes("insufficient credits") ||
    lower.includes("free auto") ||
    lower.includes("http 401") ||
    lower.includes("http 402") ||
    lower.includes("http 403") ||
    lower.includes("api_key_invalid") ||
    lower.includes("permission_denied")
  );
}

export function isRetryableError(err: unknown): boolean {
  if (isRequestCancelledError(err)) return false;
  const msg = err instanceof Error ? err.message : String(err);
  if (msg.includes("429")) return false;
  return (
    msg.includes("503") ||
    msg.includes("UNAVAILABLE") ||
    msg.includes("ECONNRESET") ||
    msg.includes("ETIMEDOUT") ||
    msg.includes("Failed to fetch") ||
    msg.includes("NetworkError")
  );
}

/** Redact sensitive API keys and authorization headers from error messages. */
function redactSecrets(text: string): string {
  return text
    .replace(/AIza[A-Za-z0-9_-]{8,}/g, "[REDACTED]")
    .replace(/sk-or-[A-Za-z0-9_-]{8,}/g, "[REDACTED]")
    .replace(/(Bearer\s+)\S+/gi, "$1[REDACTED]");
}

export function formatProviderError(err: unknown, provider?: AiProvider): string {
  if (isRequestCancelledError(err)) {
    return "Request was cancelled";
  }

  const raw =
    err instanceof Error && err.message ? err.message : "Unexpected AI request error";
  let extracted = raw;
  let statusReason = "";

  // SDK errors often embed the provider's JSON error body in the message.
  const start = raw.indexOf("{");
  if (start !== -1) {
    try {
      const parsed = JSON.parse(raw.slice(start)) as {
        error?: {
          code?: number;
          message?: string;
          status?: string;
          details?: Array<{ reason?: string }>;
        };
      };
      if (parsed?.error?.message) {
        const code = parsed.error.code ? `HTTP ${parsed.error.code}: ` : "";
        extracted = `${code}${parsed.error.message}`;
        const reasons = (parsed.error.details || [])
          .map((d) => d.reason)
          .filter(Boolean)
          .join(" ");
        statusReason = `${parsed.error.status || ""} ${reasons}`.trim();
      }
    } catch {
      // Not JSON; fall through to the raw message
    }
  }

  const scrubbed = redactSecrets(extracted);

  // If already formatted, keep it safe/idempotent
  if (
    scrubbed.startsWith("Invalid or unauthorized ") ||
    scrubbed.startsWith("Insufficient OpenRouter credits.") ||
    scrubbed.startsWith("AI provider rate limit reached ") ||
    scrubbed.startsWith("Unable to reach AI provider.") ||
    scrubbed.toLowerCase().includes("options > ai engine")
  ) {
    return scrubbed;
  }

  const lower = `${scrubbed} ${statusReason}`.toLowerCase();

  // 401 / 403 / invalid key
  if (
    lower.includes("401") ||
    lower.includes("403") ||
    lower.includes("api_key_invalid") ||
    lower.includes("permission_denied") ||
    lower.includes("invalid api key") ||
    lower.includes("api key not valid") ||
    lower.includes("api key expired")
  ) {
    const provName = provider === "openrouter" ? "OpenRouter" : "Gemini";
    return `Invalid or unauthorized ${provName} API key. Please check your key in Options > AI Engine. (${scrubbed})`;
  }

  // 402 / insufficient credits
  if (lower.includes("402") || lower.includes("insufficient credits")) {
    return `Insufficient OpenRouter credits. Top up at openrouter.ai/credits or switch to "OpenRouter · Free Auto" in Options > AI Engine. (${scrubbed})`;
  }

  // 429 / resource exhausted
  if (lower.includes("429") || lower.includes("resource_exhausted")) {
    return `AI provider rate limit reached (HTTP 429). Please wait a moment before retrying or switch models in Options. (${scrubbed})`;
  }

  // Network / fetch failures
  if (
    lower.includes("failed to fetch") ||
    lower.includes("networkerror") ||
    lower.includes("econnreset") ||
    lower.includes("etimedout")
  ) {
    return `Unable to reach AI provider. Check your internet connection or try again shortly. (${scrubbed})`;
  }

  return scrubbed;
}

export interface DirectChatParams {
  tuning: DeckTuningConfig;
  keys: ProviderKeys;
  systemPrompt: string;
  userPrompt: string;
  expectJson: boolean;
  signal?: AbortSignal;
}

export async function runDirectChat(params: DirectChatParams): Promise<string> {
  if (params.signal?.aborted) {
    throw new AiRequestCancelledError();
  }

  if (!params.userPrompt.trim()) {
    throw new Error("Missing userPrompt");
  }

  try {
    if (params.tuning.provider === "openrouter") {
      const key = params.keys.openRouterApiKey.trim();
      if (!key) {
        throw new Error(
          "No OpenRouter API key set. Open Options > AI Engine and paste your OpenRouter key, or switch to Gemini."
        );
      }
      let model = params.tuning.openRouterModel.trim();
      if (
        !OPENROUTER_MODEL_ID_RE.test(model) ||
        RETIRED_OPENROUTER_MODELS.has(model)
      ) {
        model = DEFAULT_OPENROUTER_MODEL;
      }
      return await runOpenRouterDirect(key, model, params);
    }

    const key = params.keys.geminiApiKey.trim();
    if (!key) {
      throw new Error(
        "No Gemini API key set. Open Options > AI Engine and paste a Gemini API key (free from Google AI Studio)."
      );
    }
    return await runGeminiDirect(key, params.tuning.reasoningPreset, params);
  } catch (err) {
    if (err instanceof AiRequestCancelledError) {
      throw err;
    }
    if (params.signal?.aborted && isRequestCancelledError(err)) {
      throw new AiRequestCancelledError();
    }
    throw new Error(formatProviderError(err, params.tuning.provider));
  }
}

/* ---------------- Abort-aware Sleep ---------------- */

function abortableSleep(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) {
      return reject(new AiRequestCancelledError());
    }

    let timer: ReturnType<typeof setTimeout> | undefined;

    const onAbort = () => {
      if (timer !== undefined) clearTimeout(timer);
      reject(new AiRequestCancelledError());
    };

    timer = setTimeout(() => {
      if (signal) {
        signal.removeEventListener("abort", onAbort);
      }
      resolve();
    }, ms);

    if (signal) {
      signal.addEventListener("abort", onAbort, { once: true });
    }
  });
}

/* ---------------- Gemini ---------------- */

async function runGeminiDirect(
  apiKey: string,
  preset: ReasoningPreset,
  params: DirectChatParams
): Promise<string> {
  const { model, thinkingLevel } = getGeminiPresetInfo(preset);
  const ai = new GoogleGenAI({ apiKey });

  let lastErr: unknown;
  for (let attempt = 0; attempt < 3; attempt++) {
    if (params.signal?.aborted) {
      throw new AiRequestCancelledError();
    }

    let combinedSignal: AbortSignal;
    if (params.signal) {
      combinedSignal = AbortSignal.any([
        params.signal,
        AbortSignal.timeout(REQUEST_TIMEOUT_MS),
      ]);
    } else {
      combinedSignal = AbortSignal.timeout(REQUEST_TIMEOUT_MS);
    }

    const config: {
      systemInstruction?: string;
      responseMimeType?: string;
      thinkingConfig: { thinkingLevel: (typeof ThinkingLevel)[keyof typeof ThinkingLevel] };
      abortSignal?: AbortSignal;
    } = {
      thinkingConfig: { thinkingLevel: ThinkingLevel[thinkingLevel] },
      abortSignal: combinedSignal,
    };
    if (params.systemPrompt.trim()) config.systemInstruction = params.systemPrompt;
    if (params.expectJson) config.responseMimeType = "application/json";

    try {
      const response = await ai.models.generateContent({
        model,
        contents: params.userPrompt,
        config,
      });
      const text = response.text;
      if (!text) throw new Error("Empty response from Gemini.");
      return text;
    } catch (err) {
      if (params.signal?.aborted || err instanceof AiRequestCancelledError) {
        throw new AiRequestCancelledError();
      }
      if (
        !params.signal?.aborted &&
        err instanceof DOMException &&
        (err.name === "TimeoutError" || err.name === "AbortError")
      ) {
        throw new Error(
          `Request timed out after ${Math.round(REQUEST_TIMEOUT_MS / 1000)}s.`,
          { cause: err }
        );
      }
      lastErr = err;
      if (attempt < 2 && isRetryableError(err)) {
        await abortableSleep(600 * Math.pow(2, attempt), params.signal);
        continue;
      }
      throw err;
    }
  }
  throw lastErr;
}

/* ---------------- OpenRouter ---------------- */

async function fetchWithTimeout(
  url: string,
  init: RequestInit,
  timeoutMs: number,
  callerSignal?: AbortSignal
): Promise<Response> {
  if (callerSignal?.aborted) {
    throw new AiRequestCancelledError();
  }

  let combinedSignal: AbortSignal;
  if (callerSignal) {
    combinedSignal = AbortSignal.any([callerSignal, AbortSignal.timeout(timeoutMs)]);
  } else {
    combinedSignal = AbortSignal.timeout(timeoutMs);
  }

  try {
    return await fetch(url, { ...init, signal: combinedSignal });
  } catch (err) {
    if (callerSignal?.aborted || (err instanceof DOMException && err.name === "AbortError" && callerSignal?.aborted)) {
      throw new AiRequestCancelledError();
    }
    if (
      err instanceof DOMException &&
      (err.name === "TimeoutError" || err.name === "AbortError")
    ) {
      throw new Error(`Request timed out after ${Math.round(timeoutMs / 1000)}s.`, {
        cause: err,
      });
    }
    throw err;
  }
}

async function runOpenRouterDirect(
  apiKey: string,
  model: string,
  params: DirectChatParams
): Promise<string> {
  const messages: Array<{ role: "system" | "user"; content: string }> = [];
  if (params.systemPrompt.trim()) {
    messages.push({ role: "system", content: params.systemPrompt });
  }
  messages.push({ role: "user", content: params.userPrompt });

  const makeRequest = async (withJsonFormat: boolean) => {
    if (params.signal?.aborted) {
      throw new AiRequestCancelledError();
    }
    const payload: Record<string, unknown> = { model, messages };
    if (withJsonFormat) payload.response_format = { type: "json_object" };

    const resp = await fetchWithTimeout(
      "https://openrouter.ai/api/v1/chat/completions",
      {
        method: "POST",
        headers: {
          Authorization: `Bearer ${apiKey}`,
          "Content-Type": "application/json",
          "X-Title": "NEURAL//DECK",
        },
        body: JSON.stringify(payload),
      },
      REQUEST_TIMEOUT_MS,
      params.signal
    );
    const text = await resp.text();
    let data: {
      choices?: Array<{ message?: { content?: string } }>;
      error?: { message?: string; code?: number };
    } = {};
    try {
      data = JSON.parse(text);
    } catch {
      // Plain text error body
    }
    return { ok: resp.ok, status: resp.status, data, rawText: text };
  };

  let lastErr: unknown;
  for (let attempt = 0; attempt < 3; attempt++) {
    if (params.signal?.aborted) {
      throw new AiRequestCancelledError();
    }
    try {
      let result = await makeRequest(params.expectJson);
      // Some OpenRouter models reject response_format: json_object; retry cleanly without it.
      if (!result.ok && params.expectJson && result.status === 400) {
        result = await makeRequest(false);
      }

      if (!result.ok) {
        const detail =
          result.data?.error?.message ||
          result.rawText.slice(0, 240) ||
          `OpenRouter HTTP ${result.status}`;
        throw new Error(`OpenRouter (${model}): HTTP ${result.status}: ${detail}`);
      }

      const content = result.data?.choices?.[0]?.message?.content;
      if (typeof content !== "string" || !content.trim()) {
        throw new Error(`Empty response from OpenRouter model "${model}".`);
      }
      return content;
    } catch (err) {
      if (params.signal?.aborted || err instanceof AiRequestCancelledError) {
        throw new AiRequestCancelledError();
      }
      lastErr = err;
      if (attempt < 2 && isRetryableError(err)) {
        await abortableSleep(600 * Math.pow(2, attempt), params.signal);
        continue;
      }
      throw err;
    }
  }
  throw lastErr;
}

export async function fetchOpenRouterCatalogDirect(
  signal?: AbortSignal
): Promise<{
  featured: OpenRouterModelInfo[];
  models: OpenRouterModelInfo[];
  live: boolean;
}> {
  try {
    const resp = await fetchWithTimeout(
      "https://openrouter.ai/api/v1/models",
      { headers: { Accept: "application/json" } },
      CATALOG_TIMEOUT_MS,
      signal
    );
    if (!resp.ok) {
      return {
        featured: FEATURED_OPENROUTER_MODELS,
        models: FEATURED_OPENROUTER_MODELS,
        live: false,
      };
    }
    const models = buildOpenRouterCatalog(await resp.json());
    return { featured: FEATURED_OPENROUTER_MODELS, models, live: true };
  } catch {
    return {
      featured: FEATURED_OPENROUTER_MODELS,
      models: FEATURED_OPENROUTER_MODELS,
      live: false,
    };
  }
}
