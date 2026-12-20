package com.neuraldeck.app.ai

import com.neuraldeck.app.model.AiProvider
import com.neuraldeck.app.model.DeckTuningConfig
import com.neuraldeck.app.model.OpenRouterModelInfo
import com.neuraldeck.app.model.ProviderKeys
import com.neuraldeck.app.model.ReasoningPreset

data class GeminiPresetInfo(
    val id: ReasoningPreset,
    val model: String,
    val fallbackModel: String,
    val label: String,
    val shortDesc: String,
    val thinkingLevel: String
)

val GEMINI_PRESETS: Map<ReasoningPreset, GeminiPresetInfo> = mapOf(
    ReasoningPreset.FAST to GeminiPresetInfo(
        id = ReasoningPreset.FAST,
        model = "gemini-3.5-flash-lite",
        fallbackModel = "gemini-2.5-flash",
        label = "Gemini 3.5 Flash-Lite",
        shortDesc = "Quick rapid-fire drafts",
        thinkingLevel = "MINIMAL"
    ),
    ReasoningPreset.BALANCED to GeminiPresetInfo(
        id = ReasoningPreset.BALANCED,
        model = "gemini-4-hydrogen",
        fallbackModel = "gemini-2.5-flash",
        label = "Gemini 4",
        shortDesc = "Default Gemini 4 depth",
        thinkingLevel = "MEDIUM"
    ),
    ReasoningPreset.DEEP to GeminiPresetInfo(
        id = ReasoningPreset.DEEP,
        model = "gemini-4-hydrogen",
        fallbackModel = "gemini-2.5-pro",
        label = "Gemini 4 (Deep)",
        shortDesc = "Max strategic reasoning",
        thinkingLevel = "HIGH"
    )
)

fun getGeminiPresetInfo(preset: ReasoningPreset): GeminiPresetInfo {
    return GEMINI_PRESETS[preset] ?: GEMINI_PRESETS.getValue(ReasoningPreset.BALANCED)
}

const val DEFAULT_OPENROUTER_MODEL = "openrouter/free"

val RETIRED_OPENROUTER_MODELS: Set<String> = setOf("google/gemini-2.5-flash")

val OPENROUTER_MODEL_ID_REGEX = Regex("^[a-zA-Z0-9._:/-]{2,120}$")

val FEATURED_OPENROUTER_MODELS: List<OpenRouterModelInfo> = listOf(
    OpenRouterModelInfo(id = "openrouter/free", name = "OpenRouter · Free Auto", isFree = true),
    OpenRouterModelInfo(id = "anthropic/claude-sonnet-4", name = "Anthropic · Claude Sonnet 4"),
    OpenRouterModelInfo(id = "openai/gpt-4.1", name = "OpenAI · GPT-4.1"),
    OpenRouterModelInfo(id = "openai/o4-mini", name = "OpenAI · o4-mini"),
    OpenRouterModelInfo(id = "deepseek/deepseek-r1", name = "DeepSeek · R1"),
    OpenRouterModelInfo(id = "meta-llama/llama-4-maverick", name = "Meta · Llama 4 Maverick")
)

fun getKeyPrefixWarning(provider: AiProvider, key: String): String? {
    val trimmed = key.trim()
    if (trimmed.isEmpty()) return null
    if (provider == AiProvider.GEMINI && trimmed.startsWith("sk-or-")) {
        return "This looks like an OpenRouter key (starts with sk-or-). Paste a Gemini API key starting with AIza, or switch to OpenRouter."
    }
    if (provider == AiProvider.OPENROUTER && trimmed.startsWith("AIza")) {
        return "This looks like a Gemini key (starts with AIza). Paste an OpenRouter key starting with sk-or-, or switch to Gemini."
    }
    return null
}

fun formatActiveEngineLabel(tuning: DeckTuningConfig, keys: ProviderKeys): String {
    val div = tuning.divergence.name.lowercase()
    if (tuning.provider == AiProvider.GEMINI) {
        if (keys.geminiApiKey.isBlank()) {
            return "Gemini (Add key in Options)"
        }
        val preset = getGeminiPresetInfo(tuning.reasoningPreset)
        return "${preset.label} · $div"
    }

    if (keys.openRouterApiKey.isBlank()) {
        return "OpenRouter (Add key in Options)"
    }

    val rawModelId = tuning.openRouterModel.trim()
    val modelId = if (rawModelId.isEmpty() || RETIRED_OPENROUTER_MODELS.contains(rawModelId)) {
        DEFAULT_OPENROUTER_MODEL
    } else {
        rawModelId
    }
    val featured = FEATURED_OPENROUTER_MODELS.find { it.id == modelId }
    if (featured != null) {
        return "${featured.name} · $div"
    }
    val shortName = modelId.substringAfterLast('/').ifEmpty { modelId }
    return "$shortName · $div"
}

fun redactSecrets(input: String): String {
    return input
        .replace(Regex("AIza[0-9A-Za-z_-]{20,}"), "[REDACTED_GEMINI_KEY]")
        .replace(Regex("sk-or-v1-[0-9A-Za-z_-]{16,}"), "[REDACTED_OPENROUTER_KEY]")
        .replace(Regex("sk-or-[0-9A-Za-z_-]{12,}"), "[REDACTED_OPENROUTER_KEY]")
        .replace(Regex("Bearer\\s+[0-9A-Za-z._-]{16,}", RegexOption.IGNORE_CASE), "Bearer [REDACTED]")
}

fun isAuthOrBillingError(message: String): Boolean {
    val lower = message.lowercase()
    return lower.contains("invalid api key") ||
        lower.contains("api key not valid") ||
        lower.contains("api key expired") ||
        lower.contains("options > ai engine") ||
        lower.contains("insufficient credits") ||
        lower.contains("free auto") ||
        lower.contains("http 401") ||
        lower.contains("http 402") ||
        lower.contains("http 403") ||
        lower.contains("api_key_invalid") ||
        lower.contains("permission_denied")
}
