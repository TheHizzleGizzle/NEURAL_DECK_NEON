package com.neuraldeck.app.ai

import com.neuraldeck.app.data.classifyQuadrant
import com.neuraldeck.app.data.generateId
import com.neuraldeck.app.data.normalizeTag
import com.neuraldeck.app.model.AiProvider
import com.neuraldeck.app.model.BriefFormat
import com.neuraldeck.app.model.BriefSection
import com.neuraldeck.app.model.CreativeSkill
import com.neuraldeck.app.model.DeckTuningConfig
import com.neuraldeck.app.model.DivergenceLevel
import com.neuraldeck.app.model.GraveyardEntry
import com.neuraldeck.app.model.IdeaCard
import com.neuraldeck.app.model.OpenRouterModelInfo
import com.neuraldeck.app.model.ProviderKeys
import com.neuraldeck.app.model.ReasoningPreset
import com.neuraldeck.app.model.SpliceOrigin
import com.neuraldeck.app.model.SynthesizedBrief
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class AiClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(150, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val catalogClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun divergenceDirective(level: DivergenceLevel): String = when (level) {
        DivergenceLevel.GROUNDED ->
            "Stay pragmatic, shippable, and commercially realistic. Favor concrete mechanics that can be built quickly with low risk."
        DivergenceLevel.WILD ->
            "Push for extreme originality and paradigm-breaking leaps. Challenge category conventions and explore surprising cross-domain mechanisms."
        DivergenceLevel.BALANCED ->
            "Balance creative surprise with real-world feasibility. Avoid safe cliches while keeping mechanics concrete and believable."
    }

    private fun appendContextAndGraveyard(
        globalCtx: String,
        sessionConstraints: String,
        graveyard: List<GraveyardEntry>
    ): String = buildString {
        if (globalCtx.isNotBlank()) {
            append("\n[GLOBAL PERSONA & DEFAULTS]\n")
            append(globalCtx.trim()).append('\n')
        }
        if (sessionConstraints.isNotBlank()) {
            append("\n[SESSION CONSTRAINTS & TARGET]\n")
            append(sessionConstraints.trim()).append('\n')
        }
        val active = graveyard.filter { it.activeInPrompts }
        if (active.isNotEmpty()) {
            append("\n[FORBIDDEN ANTI-PATTERNS // IDEA GRAVEYARD]\n")
            append("The user explicitly banished these directions. DO NOT propose anything similar to:\n")
            for (g in active) {
                append("- [${g.reasonTag}] ${g.antiPatternRule}\n")
            }
        }
    }

    private fun buildBrainstormSystemPrompt(
        skillInstruction: String,
        tuning: DeckTuningConfig,
        sessionConstraints: String,
        graveyard: List<GraveyardEntry>,
        count: Int
    ): String = buildString {
        append("You are NEURAL//DECK, an AI-assisted creative brainstorming engine.\n")
        append("Core Directive: $skillInstruction\n")
        append("Divergence Calibration: ${divergenceDirective(tuning.divergence)}\n")
        append("Be concrete, vivid, and opinionated. Avoid vague corporate buzzwords.\n")
        append(appendContextAndGraveyard(tuning.globalContext, sessionConstraints, graveyard))
        append(
            "\nRespond ONLY with valid JSON in this exact structure (no markdown commentary outside JSON):\n" +
                "{\n" +
                "  \"ideas\": [\n" +
                "    {\n" +
                "      \"title\": \"Punchy 2-5 Word Concept Name\",\n" +
                "      \"summary\": \"2-3 crisp sentences explaining the exact mechanic and user experience.\",\n" +
                "      \"rationale\": \"1 sharp sentence on why this angle unlocks real leverage.\",\n" +
                "      \"tags\": [\"TAG_ONE\", \"TAG_TWO\"]\n" +
                "    }\n" +
                "  ]\n" +
                "}\n" +
                "Generate exactly $count distinct items in \"ideas\"."
        )
    }

    suspend fun generateSeedIdeas(
        tuning: DeckTuningConfig,
        keys: ProviderKeys,
        seedPrompt: String,
        sessionConstraints: String,
        initialSkill: CreativeSkill?,
        graveyard: List<GraveyardEntry>
    ): List<IdeaCard> {
        val badge = initialSkill?.badge ?: "SEED"
        val accent = initialSkill?.accentColor ?: "#00F0FF"
        val count = initialSkill?.outputCount ?: 4
        val lens = initialSkill?.systemInstruction
            ?: "Generate wildly distinct, high-leverage creative angles that avoid generic advice."

        val sys = buildBrainstormSystemPrompt(lens, tuning, sessionConstraints, graveyard, count)
        val user = "Brainstorm Topic / Seed:\n$seedPrompt\n\nReturn JSON object with key \"ideas\" containing $count distinct cards."
        val raw = runDirectChat(tuning, keys, sys, user, expectJson = true)
        return parseIdeaCards(raw, parentId = null, depth = 0, badge = badge, accentColor = accent)
    }

    suspend fun sharpenSeedPrompt(
        tuning: DeckTuningConfig,
        keys: ProviderKeys,
        rawSeed: String,
        sessionConstraints: String,
        graveyard: List<GraveyardEntry>
    ): String {
        val sys = buildString {
            append("You tighten rough brainstorm ideas into razor-sharp, concrete 2-3 sentence creative briefs.\n")
            append("Preserve the user's intent, add specificity (target user, core tension, or surprising constraint), and remove vague buzzwords.\n")
            append("Do NOT output labels like [CONTEXT], bullet lists, or CO-STAR headings—just 2-3 punchy sentences ready to brainstorm from.\n")
            append(appendContextAndGraveyard(tuning.globalContext, sessionConstraints, graveyard))
            append("\nRespond ONLY with valid JSON: { \"sharpened\": \"Your 2-3 sentence sharpened seed prompt.\" }")
        }
        val raw = runDirectChat(tuning, keys, sys, "Rough seed:\n${rawSeed.trim()}", expectJson = true)
        return parseSharpenedSeed(raw)
    }

    suspend fun branchFromCard(
        tuning: DeckTuningConfig,
        keys: ProviderKeys,
        parent: IdeaCard,
        ancestorPath: List<IdeaCard>,
        existingChildTitles: List<String>,
        sessionSeed: String,
        sessionConstraints: String,
        skill: CreativeSkill,
        graveyard: List<GraveyardEntry>,
        steeringNote: String? = null
    ): List<IdeaCard> {
        val sys = buildBrainstormSystemPrompt(
            skill.systemInstruction,
            tuning,
            sessionConstraints,
            graveyard,
            skill.outputCount
        )
        val cleanSteer = steeringNote?.trim()?.takeIf { it.isNotEmpty() }
        val user = buildString {
            if (sessionSeed.isNotBlank()) {
                append("Session Root Prompt: ${sessionSeed.trim()}\n\n")
            }
            if (ancestorPath.size > 1) {
                append("Ancestor Lineage Leading Here:\n")
                ancestorPath.dropLast(1).forEachIndexed { idx, a ->
                    append("${idx + 1}. ${a.title} — ${a.summary}\n")
                }
                append('\n')
            }
            append("Target Node to Branch From:\n")
            append("- Title: ${parent.title}\n")
            append("- Summary: ${parent.summary}\n")
            if (parent.rationale.isNotBlank()) {
                append("- Rationale: ${parent.rationale}\n")
            }
            if (existingChildTitles.isNotEmpty()) {
                append("\nExisting Child Branches Already Explored (DO NOT repeat or closely paraphrase these):\n")
                existingChildTitles.forEach { append("- $it\n") }
            }
            if (cleanSteer != null) {
                append("\nHuman Steering Direction (MUST prioritize this direction):\n$cleanSteer\n")
            }
            append("\nApply the skill [${skill.name}] and return JSON with ${skill.outputCount} distinct child branch cards.")
        }

        val raw = runDirectChat(tuning, keys, sys, user, expectJson = true)
        return parseIdeaCards(
            rawContent = raw,
            parentId = parent.id,
            depth = parent.depth + 1,
            badge = skill.badge,
            accentColor = skill.accentColor,
            steeringNote = cleanSteer
        )
    }

    suspend fun mashupCards(
        tuning: DeckTuningConfig,
        keys: ProviderKeys,
        selectedCards: List<IdeaCard>,
        sessionSeed: String,
        sessionConstraints: String,
        graveyard: List<GraveyardEntry>
    ): List<IdeaCard> {
        val lens = "Synthesize unexpected hybrid concepts by fusing the strongest mechanics of ALL selected cards into cohesive, non-obvious mashups. Do not merely list features side-by-side; create emergent synergy."
        val sys = buildBrainstormSystemPrompt(lens, tuning, sessionConstraints, graveyard, count = 3)
        val user = buildString {
            if (sessionSeed.isNotBlank()) {
                append("Session Context: ${sessionSeed.trim()}\n\n")
            }
            append("Fuse these ${selectedCards.size} Idea Nodes:\n")
            selectedCards.forEachIndexed { idx, c ->
                append("${idx + 1}. [${c.title}]: ${c.summary}\n")
            }
            append("\nReturn JSON with 3 emergent hybrid mashup cards.")
        }

        val raw = runDirectChat(tuning, keys, sys, user, expectJson = true)
        val anchor = selectedCards.first()
        val origins = selectedCards.map { SpliceOrigin(id = it.id, title = it.title) }
        return parseIdeaCards(
            rawContent = raw,
            parentId = anchor.id,
            depth = anchor.depth + 1,
            badge = "SPLICE_X${selectedCards.size}",
            accentColor = "#FF2E93",
            splicedFrom = origins
        )
    }

    suspend fun synthesizeConvergenceBrief(
        tuning: DeckTuningConfig,
        keys: ProviderKeys,
        format: BriefFormat,
        starredCards: List<IdeaCard>,
        sessionSeed: String,
        sessionConstraints: String,
        graveyard: List<GraveyardEntry>
    ): SynthesizedBrief {
        val formatDirective = when (format) {
            BriefFormat.MVP_48H ->
                "Produce a razor-sharp 48-Hour MVP Execution Plan. Sections should cover: (1) Winning Wedge & Core Loop, (2) What We Explicitly Cut, (3) 48-Hour Build Slice, and (4) Falsifiable Validation Test."
            BriefFormat.TRADEOFF_MATRIX ->
                "Produce an honest Head-to-Head Tradeoff Comparison across the starred finalists. Sections should cover: (1) Strongest Contender & Why, (2) Key Tradeoffs Across Finalists, (3) Biggest Kill Risks, and (4) Recommended Hybrid or Decision."
            BriefFormat.PRODUCT_SPEC ->
                "Produce a concise 1-Page Product Decision Spec synthesizing the starred finalists into one coherent direction. Sections should cover: (1) Problem & Positioning, (2) Core Product Mechanics, (3) Anti-Patterns We Reject, and (4) First-Week Launch Scope."
        }

        val sys = buildString {
            append("You are NEURAL//DECK's Convergence Strategist. Your job is to turn messy divergent brainstorm finalists into one decisive, shippable direction.\n")
            append("$formatDirective\n")
            append("Be direct, opinionated, and grounded in the user's starred cards and their own Impact/Effort ratings. Do not invent fake numeric scores.\n")
            append(appendContextAndGraveyard(tuning.globalContext, sessionConstraints, graveyard))
            append(
                "\nRespond ONLY with valid JSON matching this exact schema:\n" +
                    "{\n" +
                    "  \"title\": \"Concise Brief Title\",\n" +
                    "  \"verdict\": \"1-2 sentence decisive recommendation.\",\n" +
                    "  \"sections\": [\n" +
                    "    { \"heading\": \"Section Heading\", \"body\": \"Crisp 2-4 sentence concrete paragraph.\" }\n" +
                    "  ],\n" +
                    "  \"nextActions\": [\"Concrete action 1\", \"Concrete action 2\", \"Concrete action 3\"]\n" +
                    "}"
            )
        }

        val user = buildString {
            append("Original Seed: ${sessionSeed.ifBlank { "Untitled Brainstorm" }}\n\nStarred Finalist Ideas:\n")
            starredCards.forEachIndexed { idx, c ->
                val ratingStr = c.ratings?.let { r ->
                    val quad = classifyQuadrant(r)?.label ?: "Rated"
                    " [User Rating: Impact ${r.impact}/5, Effort ${r.effort}/5 -> $quad]"
                } ?: ""
                append("${idx + 1}. ${c.title}$ratingStr\n   Summary: ${c.summary}\n")
                if (c.rationale.isNotBlank()) {
                    append("   Rationale: ${c.rationale}\n")
                }
            }
        }

        val raw = runDirectChat(tuning, keys, sys, user, expectJson = true)
        return parseConvergenceBrief(raw, format, starredCards)
    }

    suspend fun fetchOpenRouterModels(): List<OpenRouterModelInfo> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://openrouter.ai/api/v1/models")
                .header("Accept", "application/json")
                .build()
            val body = executeRequest(catalogClient, request).bodyText
            val root = json.parseToJsonElement(body).jsonObject
            val data = root["data"] as? JsonArray ?: return@withContext FEATURED_OPENROUTER_MODELS
            val featuredIds = FEATURED_OPENROUTER_MODELS.map { it.id }.toSet()
            val result = FEATURED_OPENROUTER_MODELS.toMutableList()
            for (el in data) {
                val obj = el as? JsonObject ?: continue
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                if (!OPENROUTER_MODEL_ID_REGEX.matches(id) ||
                    featuredIds.contains(id) ||
                    RETIRED_OPENROUTER_MODELS.contains(id)
                ) continue
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { id } ?: id
                val ctx = obj["context_length"]?.jsonPrimitive?.intOrNull
                val pricing = obj["pricing"] as? JsonObject
                val promptPrice = pricing?.get("prompt")?.jsonPrimitive?.contentOrNull
                val compPrice = pricing?.get("completion")?.jsonPrimitive?.contentOrNull
                val isFree = id == "openrouter/free" ||
                    id.endsWith(":free") ||
                    (promptPrice == "0" && compPrice == "0")
                result.add(OpenRouterModelInfo(id = id, name = name, contextLength = ctx, isFree = isFree))
                if (result.size >= 160) break
            }
            result
        } catch (_: Exception) {
            FEATURED_OPENROUTER_MODELS
        }
    }

    private suspend fun runDirectChat(
        tuning: DeckTuningConfig,
        keys: ProviderKeys,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean
    ): String = withContext(Dispatchers.IO) {
        if (userPrompt.isBlank()) throw IllegalArgumentException("Missing prompt text.")
        try {
            if (tuning.provider == AiProvider.OPENROUTER) {
                val key = keys.openRouterApiKey.trim()
                if (key.isEmpty()) {
                    throw IllegalStateException("No OpenRouter API key set. Open Options > AI Engine and paste your OpenRouter key, or switch to Gemini.")
                }
                val rawModel = tuning.openRouterModel.trim()
                val model = if (!OPENROUTER_MODEL_ID_REGEX.matches(rawModel) || RETIRED_OPENROUTER_MODELS.contains(rawModel)) {
                    DEFAULT_OPENROUTER_MODEL
                } else {
                    rawModel
                }
                runOpenRouterDirect(key, model, systemPrompt, userPrompt, expectJson)
            } else {
                val key = keys.geminiApiKey.trim()
                if (key.isEmpty()) {
                    throw IllegalStateException("No Gemini API key set. Open Options > AI Engine and paste a Gemini API key (free from Google AI Studio).")
                }
                runGeminiDirect(key, tuning.reasoningPreset, systemPrompt, userPrompt, expectJson)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            throw IOException(formatProviderError(e, tuning.provider), e)
        }
    }

    private suspend fun runGeminiDirect(
        apiKey: String,
        preset: ReasoningPreset,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean
    ): String {
        val info = getGeminiPresetInfo(preset)
        suspend fun attemptModel(modelName: String, includeThinking: Boolean): HttpResult {
            val payload = buildJsonObject {
                if (systemPrompt.isNotBlank()) {
                    put("system_instruction", buildJsonObject {
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", systemPrompt) })
                        })
                    })
                }
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", userPrompt) })
                        })
                    })
                })
                put("generationConfig", buildJsonObject {
                    if (expectJson) put("responseMimeType", "application/json")
                    if (includeThinking) {
                        put("thinkingConfig", buildJsonObject {
                            put("thinkingLevel", info.thinkingLevel)
                        })
                    }
                })
            }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
            val request = Request.Builder()
                .url(url)
                .header("x-goog-api-key", apiKey)
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            return executeRequest(client, request)
        }

        var lastError: Exception? = null
        for (attempt in 0 until 3) {
            try {
                var res = attemptModel(info.model, includeThinking = true)
                if (!res.isSuccessful && res.code == 400) {
                    res = attemptModel(info.model, includeThinking = false)
                }
                if (!res.isSuccessful && res.code == 404 && info.fallbackModel != info.model) {
                    res = attemptModel(info.fallbackModel, includeThinking = false)
                }
                if (!res.isSuccessful) {
                    val detail = extractErrorMessage(res.bodyText) ?: "HTTP ${res.code}"
                    val ex = IOException("HTTP ${res.code}: $detail")
                    if (attempt < 2 && res.code == 503) {
                        lastError = ex
                        delay(600L * (1 shl attempt))
                        continue
                    }
                    throw ex
                }
                return extractGeminiText(res.bodyText)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
                if (attempt < 2 && isRetryable(e)) {
                    delay(600L * (1 shl attempt))
                    continue
                }
                throw e
            }
        }
        throw lastError ?: IOException("Unexpected Gemini error")
    }

    private suspend fun runOpenRouterDirect(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean
    ): String {
        suspend fun makeRequest(withJsonFormat: Boolean): HttpResult {
            val payload = buildJsonObject {
                put("model", model)
                put("messages", buildJsonArray {
                    if (systemPrompt.isNotBlank()) {
                        add(buildJsonObject {
                            put("role", "system")
                            put("content", systemPrompt)
                        })
                    }
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", userPrompt)
                    })
                })
                if (withJsonFormat) {
                    put("response_format", buildJsonObject { put("type", "json_object") })
                }
            }
            val request = Request.Builder()
                .url("https://openrouter.ai/api/v1/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .header("X-Title", "NEURAL//DECK")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            return executeRequest(client, request)
        }

        var lastError: Exception? = null
        for (attempt in 0 until 3) {
            try {
                var res = makeRequest(expectJson)
                if (!res.isSuccessful && expectJson && res.code == 400) {
                    res = makeRequest(false)
                }
                if (!res.isSuccessful) {
                    val detail = extractErrorMessage(res.bodyText) ?: res.bodyText.take(240).ifBlank { "OpenRouter HTTP ${res.code}" }
                    val ex = IOException("OpenRouter ($model): HTTP ${res.code}: $detail")
                    if (attempt < 2 && res.code == 503) {
                        lastError = ex
                        delay(600L * (1 shl attempt))
                        continue
                    }
                    throw ex
                }
                val root = json.parseToJsonElement(res.bodyText).jsonObject
                val content = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("message")?.jsonObject
                    ?.get("content")?.jsonPrimitive?.contentOrNull
                if (content.isNullOrBlank()) {
                    throw IOException("Empty response from OpenRouter model \"$model\".")
                }
                return content
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
                if (attempt < 2 && isRetryable(e)) {
                    delay(600L * (1 shl attempt))
                    continue
                }
                throw e
            }
        }
        throw lastError ?: IOException("Unexpected OpenRouter error")
    }

    private fun extractGeminiText(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        val candidates = root["candidates"] as? JsonArray
            ?: throw IOException("Empty response from Gemini.")
        val parts = candidates.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts") as? JsonArray
            ?: throw IOException("Empty response from Gemini.")
        val text = parts.mapNotNull { part ->
            val obj = part as? JsonObject ?: return@mapNotNull null
            // Skip thought parts if returned separately
            val isThought = obj["thought"]?.jsonPrimitive?.contentOrNull == "true"
            if (isThought) null else obj["text"]?.jsonPrimitive?.contentOrNull
        }.joinToString("")
        if (text.isBlank()) throw IOException("Empty response from Gemini.")
        return text
    }

    private fun extractErrorMessage(body: String): String? {
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        } catch (_: Exception) {
            null
        }
    }

    private fun isRetryable(err: Exception): Boolean {
        val msg = err.message ?: ""
        if (msg.contains("429")) return false
        return msg.contains("503") ||
            msg.contains("UNAVAILABLE") ||
            msg.contains("timeout", ignoreCase = true) ||
            msg.contains("ECONNRESET")
    }

    private fun formatProviderError(err: Exception, provider: AiProvider): String {
        val scrubbed = redactSecrets(err.message ?: "Unexpected AI request error")
        val lower = scrubbed.lowercase()
        if (lower.contains("options > ai engine")) return scrubbed
        if (lower.contains("401") || lower.contains("403") || lower.contains("api_key_invalid") ||
            lower.contains("invalid api key") || lower.contains("api key not valid")
        ) {
            val name = if (provider == AiProvider.OPENROUTER) "OpenRouter" else "Gemini"
            return "Invalid or unauthorized $name API key. Check your key in Options > AI Engine. ($scrubbed)"
        }
        if (lower.contains("402") || lower.contains("insufficient credits")) {
            return "Insufficient OpenRouter credits. Top up at openrouter.ai/credits or switch to OpenRouter · Free Auto in Options > AI Engine. ($scrubbed)"
        }
        if (lower.contains("429") || lower.contains("resource_exhausted")) {
            return "AI provider rate limit reached (HTTP 429). Wait a moment before retrying or switch models in Options. ($scrubbed)"
        }
        if (lower.contains("unable to resolve host") || lower.contains("failed to connect")) {
            return "Unable to reach AI provider. Check your internet connection and try again. ($scrubbed)"
        }
        return scrubbed
    }

    private data class HttpResult(val isSuccessful: Boolean, val code: Int, val bodyText: String)

    private suspend fun executeRequest(httpClient: OkHttpClient, request: Request): HttpResult =
        suspendCancellableCoroutine { cont ->
            val call = httpClient.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (cont.isActive) {
                            cont.resume(HttpResult(resp.isSuccessful, resp.code, body))
                        }
                    }
                }
            })
        }

    private fun extractJsonBlock(text: String): String {
        var trimmed = text.trim()
        if (trimmed.startsWith("```")) {
            val firstNewline = trimmed.indexOf('\n')
            if (firstNewline != -1) trimmed = trimmed.substring(firstNewline + 1)
            if (trimmed.endsWith("```")) trimmed = trimmed.dropLast(3)
            trimmed = trimmed.trim()
        }
        val firstBrace = trimmed.indexOf('{')
        val firstBracket = trimmed.indexOf('[')
        if (firstBrace == -1 && firstBracket == -1) return trimmed
        if (firstBracket != -1 && (firstBrace == -1 || firstBracket < firstBrace)) {
            val lastBracket = trimmed.lastIndexOf(']')
            if (lastBracket > firstBracket) return trimmed.substring(firstBracket, lastBracket + 1)
        }
        if (firstBrace != -1) {
            val lastBrace = trimmed.lastIndexOf('}')
            if (lastBrace > firstBrace) return trimmed.substring(firstBrace, lastBrace + 1)
        }
        return trimmed
    }

    private fun parseIdeaCards(
        rawContent: String,
        parentId: String?,
        depth: Int,
        badge: String,
        accentColor: String,
        splicedFrom: List<SpliceOrigin>? = null,
        steeringNote: String? = null
    ): List<IdeaCard> {
        val slice = extractJsonBlock(rawContent)
        val out = mutableListOf<IdeaCard>()
        try {
            val parsed = json.parseToJsonElement(slice)
            val arr: JsonArray? = when (parsed) {
                is JsonArray -> parsed
                is JsonObject -> (parsed["ideas"] ?: parsed["cards"] ?: parsed["branches"]) as? JsonArray
                else -> null
            }
            arr?.forEachIndexed { idx, el ->
                val obj = el as? JsonObject ?: return@forEachIndexed
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { "Idea ${idx + 1}" }
                    ?: "Idea ${idx + 1}"
                val summary = obj["summary"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: obj["description"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: ""
                val rationale = obj["rationale"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: obj["why"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: ""
                val tags = (obj["tags"] as? JsonArray)?.mapNotNull { t ->
                    t.jsonPrimitive.contentOrNull?.let { normalizeTag(it) }?.takeIf { it.isNotEmpty() }
                } ?: emptyList()

                out.add(
                    IdeaCard(
                        id = generateId(),
                        parentId = parentId,
                        depth = depth,
                        title = title,
                        summary = summary,
                        rationale = rationale,
                        skillBadge = badge,
                        accentColor = accentColor,
                        tags = tags,
                        createdAt = System.currentTimeMillis(),
                        author = "ai",
                        splicedFrom = splicedFrom,
                        steeringNote = steeringNote
                    )
                )
            }
        } catch (_: Exception) {
            // Fall through to freeform card
        }

        if (out.isEmpty()) {
            out.add(
                IdeaCard(
                    id = generateId(),
                    parentId = parentId,
                    depth = depth,
                    title = "AI Synthesis Output",
                    summary = rawContent.trim(),
                    rationale = "Parsed from freeform model output.",
                    skillBadge = badge,
                    accentColor = accentColor,
                    createdAt = System.currentTimeMillis(),
                    author = "ai",
                    splicedFrom = splicedFrom,
                    steeringNote = steeringNote
                )
            )
        }
        return out
    }

    private fun parseSharpenedSeed(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw IOException("Model returned an empty response while sharpening the seed.")
        val slice = extractJsonBlock(trimmed)
        try {
            val el = json.parseToJsonElement(slice)
            if (el is JsonObject) {
                for (key in listOf("sharpened", "prompt", "seed")) {
                    val v = el[key]?.jsonPrimitive?.contentOrNull?.trim()
                    if (!v.isNullOrEmpty()) return v
                }
            } else if (el is JsonPrimitive && el.isString) {
                val v = el.content.trim()
                if (v.isNotEmpty()) return v
            }
        } catch (_: Exception) {
            // Fall back to raw text if plain string
        }
        return trimmed
    }

    private fun parseConvergenceBrief(
        raw: String,
        format: BriefFormat,
        starredCards: List<IdeaCard>
    ): SynthesizedBrief {
        val obj = try {
            json.parseToJsonElement(extractJsonBlock(raw)) as? JsonObject
        } catch (_: Exception) {
            null
        }
        val sections = (obj?.get("sections") as? JsonArray)?.mapNotNull { el ->
            val sec = el as? JsonObject ?: return@mapNotNull null
            val heading = sec["heading"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
            val body = sec["body"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
            if (heading.isEmpty() || body.isEmpty()) null else BriefSection(heading, body)
        } ?: emptyList()

        val nextActions = (obj?.get("nextActions") as? JsonArray)?.mapNotNull { el ->
            el.jsonPrimitive.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        } ?: emptyList()

        val title = obj?.get("title")?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { null }
            ?: "Synthesized Decision Brief"
        val verdict = obj?.get("verdict")?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { null }
            ?: "Consolidated recommendation from starred nodes."

        return SynthesizedBrief(
            format = format,
            title = title,
            verdict = verdict,
            sections = sections.ifEmpty {
                listOf(BriefSection("Summary", raw.trim().ifEmpty { "No response returned from model." }))
            },
            nextActions = nextActions,
            sourceCardTitles = starredCards.map { it.title },
            generatedAt = System.currentTimeMillis()
        )
    }
}
