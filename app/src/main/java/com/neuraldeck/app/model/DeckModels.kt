package com.neuraldeck.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class FilterMode {
    ALL,
    STARRED,
    ROOTS
}

@Serializable
enum class ThemeMode {
    @SerialName("dark")
    DARK,
    @SerialName("light")
    LIGHT
}

@Serializable
data class UiPreferences(
    val theme: ThemeMode = ThemeMode.DARK,
    val showGrid: Boolean = true,
    val compactCards: Boolean = false
)

@Serializable
enum class ReasoningPreset {
    @SerialName("fast")
    FAST,
    @SerialName("balanced")
    BALANCED,
    @SerialName("deep")
    DEEP
}

@Serializable
enum class DivergenceLevel {
    @SerialName("grounded")
    GROUNDED,
    @SerialName("balanced")
    BALANCED,
    @SerialName("wild")
    WILD
}

@Serializable
enum class BriefFormat(val label: String) {
    @SerialName("mvp_48h")
    MVP_48H("48h MVP"),
    @SerialName("product_spec")
    PRODUCT_SPEC("1-Page Spec"),
    @SerialName("tradeoff_matrix")
    TRADEOFF_MATRIX("Tradeoffs")
}

enum class RailTab {
    SHORTLIST,
    GRAVEYARD,
    TUNING
}

@Serializable
enum class AiProvider {
    @SerialName("gemini")
    GEMINI,
    @SerialName("openrouter")
    OPENROUTER
}

@Serializable
data class SpliceOrigin(
    val id: String,
    val title: String
)

@Serializable
data class IdeaRatings(
    val impact: Int = 3,
    val effort: Int = 3
)

@Serializable
data class IdeaCard(
    val id: String,
    val parentId: String? = null,
    val depth: Int = 0,
    val title: String,
    val summary: String,
    val rationale: String = "",
    val skillBadge: String = "SEED",
    val accentColor: String = "#00F0FF",
    val tags: List<String> = emptyList(),
    val starred: Boolean = false,
    val collapsed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val author: String = "ai", // "ai" | "human"
    val splicedFrom: List<SpliceOrigin>? = null,
    val steeringNote: String? = null,
    val ratings: IdeaRatings? = null
)

@Serializable
data class GraveyardEntry(
    val id: String,
    val reasonTag: String,
    val antiPatternRule: String,
    val activeInPrompts: Boolean = true,
    val banishedAt: Long = System.currentTimeMillis(),
    val archivedCard: IdeaCard? = null,
    val archivedSubtree: List<IdeaCard>? = null
)

@Serializable
data class CreativeSkill(
    val id: String,
    val name: String,
    val badge: String,
    val subtitle: String,
    val systemInstruction: String,
    val accentColor: String = "#00F0FF",
    val outputCount: Int = 3,
    val builtIn: Boolean = false
)

@Serializable
data class BriefSection(
    val heading: String,
    val body: String
)

@Serializable
data class SynthesizedBrief(
    val format: BriefFormat = BriefFormat.MVP_48H,
    val title: String,
    val verdict: String,
    val sections: List<BriefSection> = emptyList(),
    val nextActions: List<String> = emptyList(),
    val sourceCardTitles: List<String> = emptyList(),
    val generatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class BrainstormSession(
    val id: String,
    val title: String,
    val seedPrompt: String = "",
    val sessionConstraints: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val cards: List<IdeaCard> = emptyList(),
    val graveyard: List<GraveyardEntry> = emptyList(),
    val brief: SynthesizedBrief? = null
)

@Serializable
data class OpenRouterModelInfo(
    val id: String,
    val name: String,
    val contextLength: Int? = null,
    val isFree: Boolean = false
)

data class ProviderKeys(
    val geminiApiKey: String = "",
    val openRouterApiKey: String = ""
)

@Serializable
data class DeckTuningConfig(
    val provider: AiProvider = AiProvider.GEMINI,
    val openRouterModel: String = "openrouter/free",
    val reasoningPreset: ReasoningPreset = ReasoningPreset.BALANCED,
    val divergence: DivergenceLevel = DivergenceLevel.BALANCED,
    val globalContext: String = ""
)

enum class QuadrantLabel(val label: String) {
    QUICK_WIN("Quick Win"),
    BIG_BET("Big Bet"),
    INCREMENTAL("Incremental"),
    RECONSIDER("Reconsider")
}
