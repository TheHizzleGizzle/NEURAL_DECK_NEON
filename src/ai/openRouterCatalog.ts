import type { OpenRouterModelInfo } from "../types/deck";

export const DEFAULT_OPENROUTER_MODEL = "openrouter/free";

export const RETIRED_OPENROUTER_MODELS: ReadonlySet<string> = new Set([
  "google/gemini-2.5-flash",
]);

/** Curated quick-pick models. */
export const FEATURED_OPENROUTER_MODELS: OpenRouterModelInfo[] = [
  { id: "openrouter/free", name: "OpenRouter · Free Auto", isFree: true },
  { id: "anthropic/claude-sonnet-4", name: "Anthropic · Claude Sonnet 4" },
  { id: "openai/gpt-4.1", name: "OpenAI · GPT-4.1" },
  { id: "openai/o4-mini", name: "OpenAI · o4-mini" },
  { id: "deepseek/deepseek-r1", name: "DeepSeek · R1" },
  { id: "meta-llama/llama-4-maverick", name: "Meta · Llama 4 Maverick" },
];

export const OPENROUTER_MODEL_ID_RE = /^[a-zA-Z0-9._:/-]{2,120}$/;

/** Merge the live OpenRouter /models payload behind the featured list. */
export function buildOpenRouterCatalog(json: unknown): OpenRouterModelInfo[] {
  const featuredIds = new Set(FEATURED_OPENROUTER_MODELS.map((m) => m.id));
  const catalog: OpenRouterModelInfo[] = [...FEATURED_OPENROUTER_MODELS];
  const data = (json as { data?: unknown } | null)?.data;
  if (!Array.isArray(data)) return catalog;

  for (const raw of data) {
    const item = raw as {
      id?: unknown;
      name?: unknown;
      context_length?: unknown;
      pricing?: { prompt?: unknown; completion?: unknown };
    };
    if (
      typeof item?.id === "string" &&
      OPENROUTER_MODEL_ID_RE.test(item.id) &&
      !featuredIds.has(item.id) &&
      !RETIRED_OPENROUTER_MODELS.has(item.id)
    ) {
      const isFree =
        item.id === "openrouter/free" ||
        item.id.endsWith(":free") ||
        (String(item.pricing?.prompt) === "0" &&
          String(item.pricing?.completion) === "0");

      catalog.push({
        id: item.id,
        name:
          typeof item.name === "string" && item.name.trim()
            ? item.name.trim()
            : item.id,
        contextLength:
          typeof item.context_length === "number" ? item.context_length : undefined,
        isFree,
      });
    }
    if (catalog.length >= 160) break;
  }
  return catalog;
}
