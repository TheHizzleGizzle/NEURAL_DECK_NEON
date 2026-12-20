package com.neuraldeck.app.data

import android.content.Context
import android.content.SharedPreferences
import com.neuraldeck.app.ai.DEFAULT_OPENROUTER_MODEL
import com.neuraldeck.app.ai.RETIRED_OPENROUTER_MODELS
import com.neuraldeck.app.model.BrainstormSession
import com.neuraldeck.app.model.CreativeSkill
import com.neuraldeck.app.model.DeckTuningConfig
import com.neuraldeck.app.model.ProviderKeys
import com.neuraldeck.app.model.UiPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Serializable
data class DeckBackupPayload(
    val version: Int = 2,
    val exportedAt: String? = null,
    val sessions: List<BrainstormSession> = emptyList(),
    val customSkills: List<CreativeSkill> = emptyList(),
    val tuning: DeckTuningConfig? = null,
    val uiPrefs: UiPreferences? = null
)

enum class BackupImportMode {
    MERGE,
    REPLACE
}

data class BackupSummary(
    val sessionCount: Int,
    val cardCount: Int,
    val customSkillCount: Int
)

class DeckStorage(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val keysPrefs: SharedPreferences =
        context.getSharedPreferences(KEYS_PREFS_NAME, Context.MODE_PRIVATE)

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        isLenient = true
        coerceInputValues = true
    }

    fun loadSessions(): List<BrainstormSession> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return listOf(createStarterSession())
        return try {
            val decoded = json.decodeFromString<List<BrainstormSession>>(raw)
            if (decoded.isEmpty()) listOf(createStarterSession()) else decoded
        } catch (_: Exception) {
            listOf(createStarterSession())
        }
    }

    fun saveSessions(sessions: List<BrainstormSession>) {
        prefs.edit().putString(KEY_SESSIONS, json.encodeToString(sessions)).apply()
    }

    fun getActiveSessionId(): String? = prefs.getString(KEY_ACTIVE_SESSION, null)

    fun setActiveSessionId(id: String) {
        prefs.edit().putString(KEY_ACTIVE_SESSION, id).apply()
    }

    fun loadCustomSkills(): List<CreativeSkill> {
        val raw = prefs.getString(KEY_CUSTOM_SKILLS, null) ?: return emptyList()
        return try {
            json.decodeFromString<List<CreativeSkill>>(raw).map { it.copy(builtIn = false) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomSkills(skills: List<CreativeSkill>) {
        val customOnly = skills.filter { !it.builtIn }
        prefs.edit().putString(KEY_CUSTOM_SKILLS, json.encodeToString(customOnly)).apply()
    }

    fun loadTuningConfig(): DeckTuningConfig {
        val raw = prefs.getString(KEY_TUNING, null) ?: return DeckTuningConfig()
        return try {
            val decoded = json.decodeFromString<DeckTuningConfig>(raw)
            val model = decoded.openRouterModel.trim()
            if (model.isEmpty() || RETIRED_OPENROUTER_MODELS.contains(model)) {
                decoded.copy(openRouterModel = DEFAULT_OPENROUTER_MODEL)
            } else {
                decoded
            }
        } catch (_: Exception) {
            DeckTuningConfig()
        }
    }

    fun saveTuningConfig(config: DeckTuningConfig) {
        prefs.edit().putString(KEY_TUNING, json.encodeToString(config)).apply()
    }

    fun loadUiPreferences(): UiPreferences {
        val raw = prefs.getString(KEY_UI_PREFS, null) ?: return UiPreferences()
        return try {
            json.decodeFromString<UiPreferences>(raw)
        } catch (_: Exception) {
            UiPreferences()
        }
    }

    fun saveUiPreferences(uiPrefs: UiPreferences) {
        prefs.edit().putString(KEY_UI_PREFS, json.encodeToString(uiPrefs)).apply()
    }

    /**
     * API keys are stored in their own isolated private SharedPreferences slot
     * and are NEVER written into JSON backup exports.
     */
    fun loadProviderKeys(): ProviderKeys {
        return ProviderKeys(
            geminiApiKey = keysPrefs.getString(KEY_GEMINI_API, "") ?: "",
            openRouterApiKey = keysPrefs.getString(KEY_OPENROUTER_API, "") ?: ""
        )
    }

    fun saveProviderKeys(keys: ProviderKeys) {
        keysPrefs.edit()
            .putString(KEY_GEMINI_API, keys.geminiApiKey.trim())
            .putString(KEY_OPENROUTER_API, keys.openRouterApiKey.trim())
            .apply()
    }

    fun loadOverclockUnlocked(): Boolean = prefs.getBoolean(KEY_OVERCLOCK, false)

    fun saveOverclockUnlocked(active: Boolean) {
        prefs.edit().putBoolean(KEY_OVERCLOCK, active).apply()
    }

    fun buildBackupJson(
        sessions: List<BrainstormSession>,
        customSkills: List<CreativeSkill>,
        tuning: DeckTuningConfig,
        uiPrefs: UiPreferences
    ): String {
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val payload = DeckBackupPayload(
            version = 2,
            exportedAt = isoFormatter.format(Date()),
            sessions = sessions,
            customSkills = customSkills.filter { !it.builtIn },
            tuning = tuning,
            uiPrefs = uiPrefs
        )
        return json.encodeToString(payload)
    }

    fun parseBackupJson(rawText: String): DeckBackupPayload {
        if (rawText.isBlank()) throw IllegalArgumentException("Backup file is empty.")
        if (rawText.toByteArray().size > MAX_BACKUP_BYTES) {
            throw IllegalArgumentException("Backup file exceeds the 5 MB safety limit.")
        }
        val parsed = try {
            json.decodeFromString<DeckBackupPayload>(rawText)
        } catch (_: Exception) {
            throw IllegalArgumentException("File is not a valid NEURAL//DECK JSON backup.")
        }
        val sanitizedSessions = parsed.sessions.take(100).map { s ->
            val cardIds = s.cards.map { it.id }.toSet()
            s.copy(
                cards = s.cards.take(600).map { c ->
                    if (c.parentId != null && !cardIds.contains(c.parentId)) {
                        c.copy(parentId = null, depth = 0)
                    } else {
                        c
                    }
                }
            )
        }
        val sanitizedSkills = parsed.customSkills.take(100).map { it.copy(builtIn = false) }
        if (sanitizedSessions.isEmpty() && sanitizedSkills.isEmpty()) {
            throw IllegalArgumentException("No valid NEURAL//DECK sessions or custom skills found in this file.")
        }
        return parsed.copy(sessions = sanitizedSessions, customSkills = sanitizedSkills)
    }

    fun summarizeBackup(payload: DeckBackupPayload): BackupSummary {
        return BackupSummary(
            sessionCount = payload.sessions.size,
            cardCount = payload.sessions.sumOf { it.cards.size },
            customSkillCount = payload.customSkills.size
        )
    }

    fun mergeBackup(
        currentSessions: List<BrainstormSession>,
        currentCustomSkills: List<CreativeSkill>,
        incoming: DeckBackupPayload,
        mode: BackupImportMode
    ): Pair<List<BrainstormSession>, List<CreativeSkill>> {
        if (mode == BackupImportMode.REPLACE) {
            val nextSessions = incoming.sessions.ifEmpty { currentSessions }
            return nextSessions to incoming.customSkills
        }

        val byId = currentSessions.associateBy { it.id }.toMutableMap()
        val brandNew = mutableListOf<BrainstormSession>()
        for (inc in incoming.sessions) {
            val existing = byId[inc.id]
            if (existing == null) {
                brandNew.add(inc)
                byId[inc.id] = inc
            } else if (inc.updatedAt > existing.updatedAt) {
                byId[inc.id] = inc
            }
        }
        val mergedSessions = brandNew + currentSessions.map { byId[it.id] ?: it }

        val skillById = LinkedHashMap<String, CreativeSkill>()
        currentCustomSkills.forEach { skillById[it.id] = it }
        incoming.customSkills.forEach { skillById[it.id] = it }

        return mergedSessions to skillById.values.toList()
    }

    companion object {
        private const val PREFS_NAME = "neural_deck_data_v1"
        private const val KEYS_PREFS_NAME = "neural_deck_keys_v1"
        private const val KEY_SESSIONS = "sessions_json"
        private const val KEY_ACTIVE_SESSION = "active_session_id"
        private const val KEY_CUSTOM_SKILLS = "custom_skills_json"
        private const val KEY_TUNING = "tuning_json"
        private const val KEY_UI_PREFS = "ui_prefs_json"
        private const val KEY_OVERCLOCK = "overclock_unlocked"
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_OPENROUTER_API = "openrouter_api_key"
        private const val MAX_BACKUP_BYTES = 5 * 1024 * 1024
    }
}
