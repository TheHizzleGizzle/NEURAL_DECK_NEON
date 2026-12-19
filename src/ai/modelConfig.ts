import type {
  AiProvider,
  DeckTuningConfig,
  ProviderKeys,
  ReasoningPreset,
} from "../types/deck";
import {
  DEFAULT_OPENROUTER_MODEL,
  FEATURED_OPENROUTER_MODELS,
  RETIRED_OPENROUTER_MODELS,
} from "./openRouterCatalog";

export interface GeminiPresetInfo {
  id: ReasoningPreset;
  model: string;
  label: string;
  shortDesc: string;
  thinkingLevel: "MINIMAL" | "MEDIUM" | "HIGH";
}

export const GEMINI_PRESETS: Record<ReasoningPreset, GeminiPresetInfo> = {
  fast: {
    id: "fast",
    model: "gemini-3.5-flash-lite",
    label: "Gemini 3.5 Flash-Lite",
    shortDesc: "Quick rapid-fire drafts",
    thinkingLevel: "MINIMAL",
  },
  balanced: {
    id: "balanced",
    model: "gemini-4-hydrogen",
    label: "Gemini 4",
    shortDesc: "Default Gemini 4 depth",
    thinkingLevel: "MEDIUM",
  },
  deep: {
    id: "deep",
    model: "gemini-4-hydrogen",
    label: "Gemini 4 (Deep)",
    shortDesc: "Max strategic reasoning",
    thinkingLevel: "HIGH",
  },
};

export function getGeminiPresetInfo(preset: ReasoningPreset): GeminiPresetInfo {
  return GEMINI_PRESETS[preset] ?? GEMINI_PRESETS.balanced;
}

export function getKeyPrefixWarning(provider: AiProvider, key: string): string | null {
  const trimmed = key.trim();
  if (!trimmed) return null;

  if (provider === "gemini" && trimmed.startsWith("sk-or-")) {
    return "This looks like an OpenRouter key (starts with sk-or-). Please paste a Gemini API key starting with AIza, or switch to OpenRouter.";
  }

  if (provider === "openrouter" && trimmed.startsWith("AIza")) {
    return "This looks like a Gemini key (starts with AIza). Please paste an OpenRouter key starting with sk-or-, or switch to Gemini.";
  }

  return null;
}

export function formatActiveEngineLabel(
  tuning: DeckTuningConfig,
  keys: ProviderKeys
): string {
  if (tuning.provider === "gemini") {
    if (!keys.geminiApiKey?.trim()) {
      return "Gemini (Add key in Options)";
    }
    const preset = getGeminiPresetInfo(tuning.reasoningPreset);
    return `${preset.label} · ${tuning.divergence}`;
  }

  // OpenRouter
  if (!keys.openRouterApiKey?.trim()) {
    return "OpenRouter (Add key in Options)";
  }

  const rawModelId = tuning.openRouterModel?.trim();
  const modelId =
    !rawModelId || RETIRED_OPENROUTER_MODELS.has(rawModelId)
      ? DEFAULT_OPENROUTER_MODEL
      : rawModelId;
  const featured = FEATURED_OPENROUTER_MODELS.find((m) => m.id === modelId);
  if (featured) {
    return `${featured.name} · ${tuning.divergence}`;
  }

  const shortName = modelId.split("/").pop() || modelId;
  return `${shortName} · ${tuning.divergence}`;
}
