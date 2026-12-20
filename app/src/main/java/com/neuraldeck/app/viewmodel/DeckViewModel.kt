package com.neuraldeck.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.neuraldeck.app.ai.AiClient
import com.neuraldeck.app.ai.FEATURED_OPENROUTER_MODELS
import com.neuraldeck.app.ai.isAuthOrBillingError
import com.neuraldeck.app.ai.redactSecrets
import com.neuraldeck.app.data.BUILT_IN_SKILLS
import com.neuraldeck.app.data.BackupImportMode
import com.neuraldeck.app.data.CHAOS_GREMLIN_SKILL
import com.neuraldeck.app.data.CardMetaMaps
import com.neuraldeck.app.data.DeckBackupPayload
import com.neuraldeck.app.data.DeckStorage
import com.neuraldeck.app.data.banishCardSubtree
import com.neuraldeck.app.data.buildCardMetaMaps
import com.neuraldeck.app.data.buildVisibleTree
import com.neuraldeck.app.data.createStarterSession
import com.neuraldeck.app.data.findCardById
import com.neuraldeck.app.data.generateId
import com.neuraldeck.app.data.getActiveGraveyardEntries
import com.neuraldeck.app.data.getAncestorPath
import com.neuraldeck.app.data.getExistingChildTitles
import com.neuraldeck.app.data.normalizeTag
import com.neuraldeck.app.data.reviveGraveyardEntry
import com.neuraldeck.app.model.AiProvider
import com.neuraldeck.app.model.BrainstormSession
import com.neuraldeck.app.model.BriefFormat
import com.neuraldeck.app.model.CreativeSkill
import com.neuraldeck.app.model.DeckTuningConfig
import com.neuraldeck.app.model.FilterMode
import com.neuraldeck.app.model.GraveyardEntry
import com.neuraldeck.app.model.IdeaCard
import com.neuraldeck.app.model.IdeaRatings
import com.neuraldeck.app.model.OpenRouterModelInfo
import com.neuraldeck.app.model.ProviderKeys
import com.neuraldeck.app.model.RailTab
import com.neuraldeck.app.model.UiPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DeckError(
    val title: String,
    val details: String,
    val isAuthError: Boolean = false
)

data class DeckToast(
    val id: Long = System.currentTimeMillis(),
    val message: String,
    val canUndo: Boolean = false
)

sealed interface UndoAction {
    data class Banish(val sessionId: String, val entryId: String) : UndoAction
    data class Delete(val sessionId: String, val cards: List<IdeaCard>) : UndoAction
    data class Purge(val sessionId: String, val entry: GraveyardEntry) : UndoAction
}

data class DeckUiState(
    val sessions: List<BrainstormSession> = emptyList(),
    val activeSessionId: String = "",
    val customSkills: List<CreativeSkill> = emptyList(),
    val overclockActive: Boolean = false,
    val activeSkillId: String = "skill_diverge_10x",
    val tuning: DeckTuningConfig = DeckTuningConfig(),
    val uiPrefs: UiPreferences = UiPreferences(),
    val providerKeys: ProviderKeys = ProviderKeys(),
    val openRouterModels: List<OpenRouterModelInfo> = FEATURED_OPENROUTER_MODELS,
    val filterMode: FilterMode = FilterMode.ALL,
    val searchQuery: String = "",
    val activeTag: String? = null,
    val selectedMashupIds: List<String> = emptyList(),
    val railTab: RailTab = RailTab.SHORTLIST,
    val seedPromptInput: String = "",
    val previousSeedDraft: String? = null,
    val loadingMessage: String? = null,
    val isSharpening: Boolean = false,
    val isSynthesizing: Boolean = false,
    val errorDialog: DeckError? = null,
    val toast: DeckToast? = null,
    val openOptionsRequested: Boolean = false
) {
    val activeSession: BrainstormSession
        get() = sessions.find { it.id == activeSessionId } ?: sessions.firstOrNull() ?: createStarterSession()

    val allSkills: List<CreativeSkill>
        get() = buildList {
            addAll(BUILT_IN_SKILLS)
            addAll(customSkills)
            if (overclockActive) add(CHAOS_GREMLIN_SKILL)
        }

    val activeSkill: CreativeSkill
        get() = allSkills.find { it.id == activeSkillId } ?: BUILT_IN_SKILLS.first()

    val starredCards: List<IdeaCard>
        get() = activeSession.cards.filter { it.starred }

    val isFlatView: Boolean
        get() = filterMode != FilterMode.ALL || searchQuery.isNotBlank() || activeTag != null

    val visibleCards: List<IdeaCard>
        get() = buildVisibleTree(activeSession.cards, filterMode, searchQuery, activeTag)

    val cardMeta: CardMetaMaps
        get() = buildCardMetaMaps(activeSession.cards)

    val activeProviderHasKey: Boolean
        get() = if (tuning.provider == AiProvider.OPENROUTER) {
            providerKeys.openRouterApiKey.isNotBlank()
        } else {
            providerKeys.geminiApiKey.isNotBlank()
        }

    val isAnyAiBusy: Boolean
        get() = loadingMessage != null || isSharpening || isSynthesizing

    val activeAiStatus: String?
        get() = loadingMessage
            ?: if (isSharpening) "Sharpening seed prompt..."
            else if (isSynthesizing) "Synthesizing decision brief..."
            else null
}

class DeckViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = DeckStorage(application.applicationContext)
    private val aiClient = AiClient()

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<DeckUiState> = _uiState.asStateFlow()

    private var activeAiJob: Job? = null
    private var lastUndoAction: UndoAction? = null
    private val brandTapTimestamps = mutableListOf<Long>()
    private var modelsLoaded = false

    private fun loadInitialState(): DeckUiState {
        val sessions = storage.loadSessions()
        val savedActiveId = storage.getActiveSessionId()
        val activeSession = sessions.find { it.id == savedActiveId } ?: sessions.first()
        val customSkills = storage.loadCustomSkills()
        val overclock = storage.loadOverclockUnlocked()
        val tuning = storage.loadTuningConfig()
        val uiPrefs = storage.loadUiPreferences()
        val providerKeys = storage.loadProviderKeys()

        return DeckUiState(
            sessions = sessions,
            activeSessionId = activeSession.id,
            customSkills = customSkills,
            overclockActive = overclock,
            activeSkillId = BUILT_IN_SKILLS.first().id,
            tuning = tuning,
            uiPrefs = uiPrefs,
            providerKeys = providerKeys,
            seedPromptInput = activeSession.seedPrompt
        )
    }

    fun loadOpenRouterCatalogIfNeeded() {
        if (modelsLoaded) return
        modelsLoaded = true
        viewModelScope.launch {
            val catalog = aiClient.fetchOpenRouterModels()
            _uiState.update { it.copy(openRouterModels = catalog) }
        }
    }

    private fun persistSessions(sessions: List<BrainstormSession>) {
        storage.saveSessions(sessions)
    }

    private fun updateSessionById(
        sessionId: String,
        updater: (BrainstormSession) -> BrainstormSession
    ) {
        _uiState.update { state ->
            val updated = state.sessions.map { s ->
                if (s.id == sessionId) updater(s).copy(updatedAt = System.currentTimeMillis()) else s
            }
            persistSessions(updated)
            state.copy(sessions = updated)
        }
    }

    private fun updateActiveSession(updater: (BrainstormSession) -> BrainstormSession) {
        updateSessionById(_uiState.value.activeSession.id, updater)
    }

    fun showToast(message: String, undoAction: UndoAction? = null) {
        lastUndoAction = undoAction
        _uiState.update {
            it.copy(toast = DeckToast(message = message, canUndo = undoAction != null))
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toast = null) }
    }

    fun consumeOpenOptionsRequest() {
        _uiState.update { it.copy(openOptionsRequested = false) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorDialog = null) }
    }

    fun performUndo() {
        val action = lastUndoAction ?: return
        lastUndoAction = null
        when (action) {
            is UndoAction.Banish -> {
                updateSessionById(action.sessionId) { s ->
                    val revived = reviveGraveyardEntry(s, action.entryId)
                    s.copy(cards = revived.cards, graveyard = revived.graveyard)
                }
                showToast("Restored banished idea back to tree.")
            }
            is UndoAction.Delete -> {
                updateSessionById(action.sessionId) { s ->
                    val existingIds = s.cards.map { it.id }.toSet()
                    val toRestore = action.cards.filter { !existingIds.contains(it.id) }
                    s.copy(cards = toRestore + s.cards)
                }
                showToast("Restored deleted ideas.")
            }
            is UndoAction.Purge -> {
                updateSessionById(action.sessionId) { s ->
                    if (s.graveyard.any { it.id == action.entry.id }) s
                    else s.copy(graveyard = listOf(action.entry) + s.graveyard)
                }
                showToast("Restored graveyard rule.")
            }
        }
    }

    /* --- Brand Overclock Easter Egg (5 taps) --- */

    fun onBrandTap() {
        val now = System.currentTimeMillis()
        brandTapTimestamps.add(now)
        brandTapTimestamps.removeAll { now - it > 2500L }
        if (brandTapTimestamps.size >= 5) {
            brandTapTimestamps.clear()
            toggleOverclock()
        }
    }

    fun toggleOverclock() {
        val next = !_uiState.value.overclockActive
        storage.saveOverclockUnlocked(next)
        _uiState.update { state ->
            val nextSkillId = if (next) {
                CHAOS_GREMLIN_SKILL.id
            } else if (state.activeSkillId == CHAOS_GREMLIN_SKILL.id) {
                BUILT_IN_SKILLS.first().id
            } else {
                state.activeSkillId
            }
            state.copy(overclockActive = next, activeSkillId = nextSkillId)
        }
        showToast(
            if (next) "OVERCLOCK ENGAGED — [CHAOS_GREMLIN] cartridge unlocked!"
            else "Overclock cooled down."
        )
    }

    /* --- Filters, Seed Input & Rail --- */

    fun setFilterMode(mode: FilterMode) {
        _uiState.update {
            it.copy(
                filterMode = mode,
                activeTag = if (mode == FilterMode.ALL) null else it.activeTag
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleTagFilter(tag: String) {
        val norm = normalizeTag(tag)
        _uiState.update { state ->
            state.copy(activeTag = if (state.activeTag == norm) null else norm)
        }
    }

    fun clearTagFilter() {
        _uiState.update { it.copy(activeTag = null) }
    }

    fun resetFilters() {
        _uiState.update { it.copy(filterMode = FilterMode.ALL, searchQuery = "", activeTag = null) }
    }

    fun setRailTab(tab: RailTab) {
        _uiState.update { it.copy(railTab = tab) }
    }

    fun updateSeedInput(text: String) {
        _uiState.update {
            it.copy(
                seedPromptInput = text,
                previousSeedDraft = if (text != it.seedPromptInput) null else it.previousSeedDraft
            )
        }
        updateActiveSession { it.copy(seedPrompt = text) }
    }

    fun revertSeedDraft() {
        val prev = _uiState.value.previousSeedDraft ?: return
        _uiState.update { it.copy(seedPromptInput = prev, previousSeedDraft = null) }
        updateActiveSession { it.copy(seedPrompt = prev) }
    }

    /* --- Settings & Preferences --- */

    fun updateUiPreferences(prefs: UiPreferences) {
        storage.saveUiPreferences(prefs)
        _uiState.update { it.copy(uiPrefs = prefs) }
    }

    fun updateTuningConfig(config: DeckTuningConfig) {
        storage.saveTuningConfig(config)
        _uiState.update { it.copy(tuning = config) }
        if (config.provider == AiProvider.OPENROUTER) {
            loadOpenRouterCatalogIfNeeded()
        }
    }

    fun updateProviderKeys(keys: ProviderKeys) {
        storage.saveProviderKeys(keys)
        _uiState.update { it.copy(providerKeys = keys) }
    }

    fun updateSessionConstraints(value: String) {
        updateActiveSession { it.copy(sessionConstraints = value) }
    }

    /* --- AI Operations --- */

    fun cancelActiveAiRequest() {
        activeAiJob?.cancel()
        activeAiJob = null
        _uiState.update {
            it.copy(loadingMessage = null, isSharpening = false, isSynthesizing = false)
        }
        showToast("AI request cancelled.")
    }

    private fun ensureProviderKey(): Boolean {
        if (_uiState.value.activeProviderHasKey) return true
        _uiState.update { it.copy(openOptionsRequested = true) }
        showToast("Add a Gemini or OpenRouter key in Options to start generating ideas.")
        return false
    }

    private fun handleAiFailure(title: String, err: Throwable) {
        if (err is CancellationException) return
        val details = redactSecrets(err.message ?: "Unexpected AI request error")
        _uiState.update {
            it.copy(
                errorDialog = DeckError(
                    title = title,
                    details = details,
                    isAuthError = isAuthOrBillingError(details)
                )
            )
        }
    }

    fun sparkRootIdeas() {
        val state = _uiState.value
        if (state.isAnyAiBusy) return
        if (!ensureProviderKey()) return
        val seed = state.seedPromptInput.trim()
        if (seed.isEmpty()) {
            showToast("Enter a seed idea in the bottom dock first.")
            return
        }

        val targetSessionId = state.activeSession.id
        val constraints = state.activeSession.sessionConstraints
        val graveyard = getActiveGraveyardEntries(state.activeSession)
        val skill = state.activeSkill
        val tuning = state.tuning
        val keys = state.providerKeys

        updateSessionById(targetSessionId) { it.copy(seedPrompt = seed) }
        _uiState.update { it.copy(loadingMessage = "Sparking root ideas with [${skill.badge}]...") }

        activeAiJob = viewModelScope.launch {
            try {
                val generated = aiClient.generateSeedIdeas(
                    tuning = tuning,
                    keys = keys,
                    seedPrompt = seed,
                    sessionConstraints = constraints,
                    initialSkill = skill,
                    graveyard = graveyard
                )
                updateSessionById(targetSessionId) { s ->
                    s.copy(seedPrompt = seed, cards = generated + s.cards)
                }
                if (_uiState.value.activeSessionId == targetSessionId) {
                    resetFilters()
                }
                showToast("Sparked ${generated.size} ideas via [${skill.badge}].")
            } catch (e: Throwable) {
                handleAiFailure("Spark Failed", e)
            } finally {
                _uiState.update { it.copy(loadingMessage = null) }
            }
        }
    }

    fun sharpenSeed() {
        val state = _uiState.value
        if (state.isAnyAiBusy) return
        if (!ensureProviderKey()) return
        val raw = state.seedPromptInput.trim()
        if (raw.isEmpty()) {
            showToast("Type a rough seed idea first to sharpen it.")
            return
        }

        val targetSessionId = state.activeSession.id
        val constraints = state.activeSession.sessionConstraints
        val graveyard = getActiveGraveyardEntries(state.activeSession)
        val tuning = state.tuning
        val keys = state.providerKeys

        _uiState.update { it.copy(isSharpening = true) }
        activeAiJob = viewModelScope.launch {
            try {
                val sharpened = aiClient.sharpenSeedPrompt(
                    tuning = tuning,
                    keys = keys,
                    rawSeed = raw,
                    sessionConstraints = constraints,
                    graveyard = graveyard
                )
                updateSessionById(targetSessionId) { it.copy(seedPrompt = sharpened) }
                if (_uiState.value.activeSessionId == targetSessionId) {
                    _uiState.update { it.copy(previousSeedDraft = raw, seedPromptInput = sharpened) }
                }
                showToast("Seed sharpened. Ready to spark.")
            } catch (e: Throwable) {
                handleAiFailure("Sharpen Failed", e)
            } finally {
                _uiState.update { it.copy(isSharpening = false) }
            }
        }
    }

    fun branchCardWithSkill(parent: IdeaCard, skill: CreativeSkill, steeringNote: String? = null) {
        val state = _uiState.value
        if (state.isAnyAiBusy) return
        if (!ensureProviderKey()) return

        val targetSessionId = state.activeSession.id
        val sessionSeed = state.activeSession.seedPrompt
        val constraints = state.activeSession.sessionConstraints
        val graveyard = getActiveGraveyardEntries(state.activeSession)
        val ancestorPath = getAncestorPath(state.activeSession.cards, parent.id)
        val existingChildren = getExistingChildTitles(state.activeSession.cards, parent.id)
        val tuning = state.tuning
        val keys = state.providerKeys

        updateSessionById(targetSessionId) { s ->
            s.copy(cards = s.cards.map { if (it.id == parent.id) it.copy(collapsed = false) else it })
        }

        val cleanSteer = steeringNote?.trim()?.takeIf { it.isNotEmpty() }
        _uiState.update {
            it.copy(
                loadingMessage = if (cleanSteer != null) {
                    "Branching \"${parent.title}\" with steering..."
                } else {
                    "Branching \"${parent.title}\" via [${skill.badge}]..."
                }
            )
        }

        activeAiJob = viewModelScope.launch {
            try {
                val children = aiClient.branchFromCard(
                    tuning = tuning,
                    keys = keys,
                    parent = parent,
                    ancestorPath = ancestorPath,
                    existingChildTitles = existingChildren,
                    sessionSeed = sessionSeed,
                    sessionConstraints = constraints,
                    skill = skill,
                    graveyard = graveyard,
                    steeringNote = cleanSteer
                )
                updateSessionById(targetSessionId) { s ->
                    val nextCards = s.cards.toMutableList()
                    val idx = nextCards.indexOfFirst { it.id == parent.id }
                    if (idx >= 0) {
                        nextCards.addAll(idx + 1, children)
                    } else {
                        nextCards.addAll(0, children.map { it.copy(parentId = null, depth = 0) })
                    }
                    s.copy(cards = nextCards)
                }
                if (_uiState.value.activeSessionId == targetSessionId) {
                    resetFilters()
                }
                showToast("Added ${children.size} branches under \"${parent.title}\".")
            } catch (e: Throwable) {
                handleAiFailure("Branch Failed", e)
            } finally {
                _uiState.update { it.copy(loadingMessage = null) }
            }
        }
    }

    fun executeMashup() {
        val state = _uiState.value
        if (state.isAnyAiBusy) return
        if (!ensureProviderKey()) return
        if (state.selectedMashupIds.size < 2) {
            showToast("Select at least 2 idea cards with [+ Splice] to fuse them.")
            return
        }

        val targetSessionId = state.activeSession.id
        val selectedCards = state.selectedMashupIds.mapNotNull { id ->
            findCardById(state.activeSession.cards, id)
        }
        if (selectedCards.size < 2) return

        val sessionSeed = state.activeSession.seedPrompt
        val constraints = state.activeSession.sessionConstraints
        val graveyard = getActiveGraveyardEntries(state.activeSession)
        val tuning = state.tuning
        val keys = state.providerKeys

        _uiState.update { it.copy(loadingMessage = "Splicing ${selectedCards.size} ideas into hybrids...") }
        activeAiJob = viewModelScope.launch {
            try {
                val hybrids = aiClient.mashupCards(
                    tuning = tuning,
                    keys = keys,
                    selectedCards = selectedCards,
                    sessionSeed = sessionSeed,
                    sessionConstraints = constraints,
                    graveyard = graveyard
                )
                val anchor = selectedCards.first()
                updateSessionById(targetSessionId) { s ->
                    val nextCards = s.cards.map { if (it.id == anchor.id) it.copy(collapsed = false) else it }
                        .toMutableList()
                    val idx = nextCards.indexOfFirst { it.id == anchor.id }
                    if (idx >= 0) {
                        nextCards.addAll(idx + 1, hybrids)
                    } else {
                        nextCards.addAll(0, hybrids.map { it.copy(parentId = null, depth = 0) })
                    }
                    s.copy(cards = nextCards)
                }
                if (_uiState.value.activeSessionId == targetSessionId) {
                    _uiState.update { it.copy(selectedMashupIds = emptyList()) }
                    resetFilters()
                }
                showToast("Spliced ${hybrids.size} hybrid concepts.")
            } catch (e: Throwable) {
                handleAiFailure("Splice Failed", e)
            } finally {
                _uiState.update { it.copy(loadingMessage = null) }
            }
        }
    }

    fun synthesizeBrief(format: BriefFormat) {
        val state = _uiState.value
        if (state.isAnyAiBusy) return
        if (!ensureProviderKey()) return
        val finalists = state.starredCards
        if (finalists.isEmpty()) {
            showToast("Star at least one idea card first.")
            return
        }

        val targetSessionId = state.activeSession.id
        val sessionSeed = state.activeSession.seedPrompt
        val constraints = state.activeSession.sessionConstraints
        val graveyard = getActiveGraveyardEntries(state.activeSession)
        val tuning = state.tuning
        val keys = state.providerKeys

        _uiState.update { it.copy(isSynthesizing = true) }
        activeAiJob = viewModelScope.launch {
            try {
                val brief = aiClient.synthesizeConvergenceBrief(
                    tuning = tuning,
                    keys = keys,
                    format = format,
                    starredCards = finalists,
                    sessionSeed = sessionSeed,
                    sessionConstraints = constraints,
                    graveyard = graveyard
                )
                updateSessionById(targetSessionId) { it.copy(brief = brief) }
                showToast("Decision brief synthesized.")
            } catch (e: Throwable) {
                handleAiFailure("Synthesis Failed", e)
            } finally {
                _uiState.update { it.copy(isSynthesizing = false) }
            }
        }
    }

    fun clearBrief() {
        updateActiveSession { it.copy(brief = null) }
    }

    /* --- Human Card Authoring & Mutations --- */

    fun createManualCard(
        parentId: String?,
        title: String,
        summary: String,
        rationale: String,
        tags: List<String>
    ) {
        val session = _uiState.value.activeSession
        val parent = findCardById(session.cards, parentId)
        val newCard = IdeaCard(
            id = generateId(),
            parentId = parent?.id,
            depth = if (parent != null) parent.depth + 1 else 0,
            title = title.trim(),
            summary = summary.trim(),
            rationale = rationale.trim(),
            skillBadge = "HUMAN",
            accentColor = "#39FF88",
            tags = tags,
            createdAt = System.currentTimeMillis(),
            author = "human"
        )
        updateActiveSession { s ->
            val nextCards = s.cards.map { if (parent != null && it.id == parent.id) it.copy(collapsed = false) else it }
                .toMutableList()
            if (parent != null) {
                val idx = nextCards.indexOfFirst { it.id == parent.id }
                if (idx >= 0) {
                    nextCards.add(idx + 1, newCard)
                    return@updateActiveSession s.copy(cards = nextCards)
                }
            }
            s.copy(cards = listOf(newCard) + nextCards)
        }
        resetFilters()
        showToast("Added \"$title\" to tree.")
    }

    fun saveCardEdit(cardId: String, title: String, summary: String, rationale: String, tags: List<String>) {
        updateActiveSession { s ->
            s.copy(
                cards = s.cards.map {
                    if (it.id == cardId) {
                        it.copy(title = title.trim(), summary = summary.trim(), rationale = rationale.trim(), tags = tags)
                    } else it
                }
            )
        }
        showToast("Idea updated.")
    }

    fun updateCardRatings(cardId: String, ratings: IdeaRatings) {
        updateActiveSession { s ->
            s.copy(cards = s.cards.map { if (it.id == cardId) it.copy(ratings = ratings) else it })
        }
    }

    fun toggleCollapse(card: IdeaCard) {
        updateActiveSession { s ->
            s.copy(cards = s.cards.map { if (it.id == card.id) it.copy(collapsed = !it.collapsed) else it })
        }
    }

    fun toggleStar(card: IdeaCard) {
        updateActiveSession { s ->
            s.copy(cards = s.cards.map { if (it.id == card.id) it.copy(starred = !it.starred) else it })
        }
    }

    fun toggleSelectMashup(card: IdeaCard) {
        _uiState.update { state ->
            val next = if (state.selectedMashupIds.contains(card.id)) {
                state.selectedMashupIds.filter { it != card.id }
            } else {
                state.selectedMashupIds + card.id
            }
            state.copy(selectedMashupIds = next)
        }
    }

    fun clearMashupSelection() {
        _uiState.update { it.copy(selectedMashupIds = emptyList()) }
    }

    fun banishCard(card: IdeaCard, reasonCode: String, customRule: String) {
        val session = _uiState.value.activeSession
        val result = banishCardSubtree(session, card, reasonCode, customRule)
        val archivedCards = session.cards.filter { result.removedIds.contains(it.id) }

        _uiState.update { state ->
            state.copy(selectedMashupIds = state.selectedMashupIds.filter { !result.removedIds.contains(it) })
        }
        updateSessionById(session.id) { s ->
            s.copy(cards = result.cards, graveyard = result.graveyard)
        }

        val count = result.removedIds.size
        if (reasonCode != "DELETE_ONLY") {
            val createdEntry = result.graveyard.firstOrNull()
            showToast(
                message = if (count > 1) "Banished \"${card.title}\" + ${count - 1} child ideas."
                else "Banished \"${card.title}\" to Graveyard.",
                undoAction = createdEntry?.let { UndoAction.Banish(session.id, it.id) }
            )
        } else {
            showToast(
                message = if (count > 1) "Deleted \"${card.title}\" + ${count - 1} child ideas."
                else "Deleted \"${card.title}\".",
                undoAction = archivedCards.takeIf { it.isNotEmpty() }?.let { UndoAction.Delete(session.id, it) }
            )
        }
    }

    /* --- Graveyard Actions --- */

    fun toggleGraveMute(entryId: String) {
        updateActiveSession { s ->
            s.copy(
                graveyard = s.graveyard.map {
                    if (it.id == entryId) it.copy(activeInPrompts = !it.activeInPrompts) else it
                }
            )
        }
    }

    fun reviveGraveEntry(entry: GraveyardEntry) {
        val session = _uiState.value.activeSession
        val result = reviveGraveyardEntry(session, entry.id)
        updateActiveSession { it.copy(cards = result.cards, graveyard = result.graveyard) }
        showToast(
            if (result.revivedCount > 1) "Revived branch (${result.revivedCount} ideas) back to tree."
            else "Idea revived back to tree."
        )
    }

    fun purgeGraveEntry(entryId: String) {
        val session = _uiState.value.activeSession
        val removed = session.graveyard.find { it.id == entryId }
        updateSessionById(session.id) { s ->
            s.copy(graveyard = s.graveyard.filter { it.id != entryId })
        }
        showToast(
            message = "Graveyard entry purged.",
            undoAction = removed?.let { UndoAction.Purge(session.id, it) }
        )
    }

    /* --- Skills Actions --- */

    fun selectSkill(skill: CreativeSkill, targetCard: IdeaCard? = null) {
        _uiState.update { it.copy(activeSkillId = skill.id) }
        if (targetCard != null) {
            branchCardWithSkill(targetCard, skill)
        }
    }

    fun forgeCustomSkill(name: String, badge: String, systemInstruction: String) {
        val cleanName = name.trim()
        val cleanSys = systemInstruction.trim()
        if (cleanName.isEmpty() || cleanSys.isEmpty()) {
            showToast("Skill name and instruction are required.")
            return
        }
        val cleanBadge = badge.trim().uppercase().replace(Regex("\\s+"), "_").ifEmpty {
            cleanName.take(8).uppercase().replace(Regex("\\s+"), "_")
        }
        val custom = CreativeSkill(
            id = "custom_${generateId()}",
            name = cleanName,
            badge = cleanBadge,
            subtitle = if (cleanSys.length > 70) "${cleanSys.take(67)}..." else cleanSys,
            systemInstruction = cleanSys,
            accentColor = "#39FF88",
            outputCount = 3,
            builtIn = false
        )
        val nextCustom = _uiState.value.customSkills + custom
        storage.saveCustomSkills(nextCustom)
        _uiState.update { it.copy(customSkills = nextCustom, activeSkillId = custom.id) }
        showToast("Forged custom skill [$cleanBadge].")
    }

    fun deleteCustomSkill(skillId: String) {
        val nextCustom = _uiState.value.customSkills.filter { it.id != skillId }
        storage.saveCustomSkills(nextCustom)
        _uiState.update { state ->
            val nextActive = if (state.activeSkillId == skillId) BUILT_IN_SKILLS.first().id else state.activeSkillId
            state.copy(customSkills = nextCustom, activeSkillId = nextActive)
        }
        showToast("Deleted custom skill.")
    }

    /* --- Sessions Management --- */

    fun selectSession(sessionId: String) {
        val found = _uiState.value.sessions.find { it.id == sessionId } ?: return
        storage.setActiveSessionId(found.id)
        _uiState.update {
            it.copy(
                activeSessionId = found.id,
                seedPromptInput = found.seedPrompt,
                previousSeedDraft = null,
                selectedMashupIds = emptyList(),
                filterMode = FilterMode.ALL,
                searchQuery = "",
                activeTag = null
            )
        }
    }

    fun createSession(rawName: String) {
        val name = rawName.trim().uppercase().replace(Regex("\\s+"), "_").ifEmpty {
            "SESSION_${_uiState.value.sessions.size + 1}"
        }
        val newSession = createStarterSession(title = name)
        val nextSessions = listOf(newSession) + _uiState.value.sessions
        persistSessions(nextSessions)
        storage.setActiveSessionId(newSession.id)
        _uiState.update {
            it.copy(
                sessions = nextSessions,
                activeSessionId = newSession.id,
                seedPromptInput = "",
                previousSeedDraft = null,
                selectedMashupIds = emptyList(),
                filterMode = FilterMode.ALL,
                searchQuery = "",
                activeTag = null
            )
        }
        showToast("Created session [$name].")
    }

    fun renameCurrentSession(rawName: String) {
        val name = rawName.trim().uppercase().replace(Regex("\\s+"), "_")
        if (name.isEmpty()) return
        updateActiveSession { it.copy(title = name) }
        showToast("Renamed session to [$name].")
    }

    fun deleteCurrentSession() {
        val state = _uiState.value
        if (state.sessions.size <= 1) return
        val remaining = state.sessions.filter { it.id != state.activeSession.id }
        val nextActive = remaining.first()
        persistSessions(remaining)
        storage.setActiveSessionId(nextActive.id)
        _uiState.update {
            it.copy(
                sessions = remaining,
                activeSessionId = nextActive.id,
                seedPromptInput = nextActive.seedPrompt,
                previousSeedDraft = null,
                selectedMashupIds = emptyList()
            )
        }
        showToast("Session deleted.")
    }

    /* --- JSON Backup Export / Import --- */

    fun buildBackupJson(): String {
        val state = _uiState.value
        return storage.buildBackupJson(state.sessions, state.customSkills, state.tuning, state.uiPrefs)
    }

    fun parseBackupJson(rawText: String): Result<DeckBackupPayload> {
        return runCatching { storage.parseBackupJson(rawText) }
    }

    fun summarizeBackup(payload: DeckBackupPayload) = storage.summarizeBackup(payload)

    fun importBackup(payload: DeckBackupPayload, mode: BackupImportMode) {
        val state = _uiState.value
        val (nextSessions, nextCustomSkills) = storage.mergeBackup(
            state.sessions,
            state.customSkills,
            payload,
            mode
        )
        persistSessions(nextSessions)
        storage.saveCustomSkills(nextCustomSkills)

        val nextTuning = if (mode == BackupImportMode.REPLACE && payload.tuning != null) {
            storage.saveTuningConfig(payload.tuning)
            payload.tuning
        } else {
            state.tuning
        }
        val nextPrefs = if (mode == BackupImportMode.REPLACE && payload.uiPrefs != null) {
            storage.saveUiPreferences(payload.uiPrefs)
            payload.uiPrefs
        } else {
            state.uiPrefs
        }

        val active = nextSessions.find { it.id == state.activeSessionId } ?: nextSessions.first()
        storage.setActiveSessionId(active.id)

        _uiState.update {
            it.copy(
                sessions = nextSessions,
                activeSessionId = active.id,
                seedPromptInput = active.seedPrompt,
                customSkills = nextCustomSkills,
                tuning = nextTuning,
                uiPrefs = nextPrefs,
                selectedMashupIds = emptyList()
            )
        }
        showToast(
            if (mode == BackupImportMode.REPLACE) "Restored ${nextSessions.size} sessions from backup."
            else "Merged backup into local deck (${nextSessions.size} sessions total)."
        )
    }
}
