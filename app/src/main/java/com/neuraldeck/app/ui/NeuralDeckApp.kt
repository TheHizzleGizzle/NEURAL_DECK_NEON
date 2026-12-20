package com.neuraldeck.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neuraldeck.app.R
import com.neuraldeck.app.ai.formatActiveEngineLabel
import com.neuraldeck.app.data.DeckBackupPayload
import com.neuraldeck.app.data.sessionToMarkdown
import com.neuraldeck.app.model.AiProvider
import com.neuraldeck.app.model.FilterMode
import com.neuraldeck.app.model.IdeaCard
import com.neuraldeck.app.model.RailTab
import com.neuraldeck.app.model.SynthesizedBrief
import com.neuraldeck.app.ui.components.BanishDialog
import com.neuraldeck.app.ui.components.CyberButton
import com.neuraldeck.app.ui.components.CyberButtonVariant
import com.neuraldeck.app.ui.components.CyberTextField
import com.neuraldeck.app.ui.components.DeckErrorDialog
import com.neuraldeck.app.ui.components.ExportMarkdownDialog
import com.neuraldeck.app.ui.components.ForgeSkillDialog
import com.neuraldeck.app.ui.components.IdeaCardItem
import com.neuraldeck.app.ui.components.ManualCardDialog
import com.neuraldeck.app.ui.components.OptionsDialog
import com.neuraldeck.app.ui.components.SessionSwitcherDialog
import com.neuraldeck.app.ui.components.SkillsPickerContent
import com.neuraldeck.app.ui.components.TextPromptDialog
import com.neuraldeck.app.ui.components.WorkstationRailPanel
import com.neuraldeck.app.ui.components.cyberGridBackdrop
import com.neuraldeck.app.ui.components.pixelShadow
import com.neuraldeck.app.ui.theme.LocalDeckColors
import com.neuraldeck.app.viewmodel.DeckViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeuralDeckApp(viewModel: DeckViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalDeckColors.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Modal & Sheet states
    var mobileRailOpen by remember { mutableStateOf(false) }
    var skillsSheetOpen by remember { mutableStateOf(false) }
    var skillsTargetCard by remember { mutableStateOf<IdeaCard?>(null) }
    var optionsOpen by remember { mutableStateOf(false) }
    var sessionSwitcherOpen by remember { mutableStateOf(false) }
    var createSessionOpen by remember { mutableStateOf(false) }
    var renameSessionOpen by remember { mutableStateOf(false) }
    var manualComposerOpen by remember { mutableStateOf(false) }
    var manualParentCard by remember { mutableStateOf<IdeaCard?>(null) }
    var banishTarget by remember { mutableStateOf<IdeaCard?>(null) }
    var forgeSkillOpen by remember { mutableStateOf(false) }
    var exportDialogOpen by remember { mutableStateOf(false) }

    // Backup import state inside Options
    var pendingBackup by remember { mutableStateOf<DeckBackupPayload?>(null) }
    var backupError by remember { mutableStateOf<String?>(null) }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        backupError = null
        try {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("Unable to read selected file.")
            val result = viewModel.parseBackupJson(raw)
            result.onSuccess { payload ->
                pendingBackup = payload
            }.onFailure { err ->
                pendingBackup = null
                backupError = err.message ?: "Invalid backup JSON."
            }
        } catch (e: Exception) {
            pendingBackup = null
            backupError = e.message ?: "Could not read backup file."
        }
    }

    LaunchedEffect(state.openOptionsRequested) {
        if (state.openOptionsRequested) {
            optionsOpen = true
            viewModel.consumeOpenOptionsRequest()
        }
    }

    LaunchedEffect(optionsOpen, state.tuning.provider) {
        if (optionsOpen && state.tuning.provider == AiProvider.OPENROUTER) {
            viewModel.loadOpenRouterCatalogIfNeeded()
        }
    }

    LaunchedEffect(state.toast?.id) {
        val toast = state.toast ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = toast.message,
            actionLabel = if (toast.canUndo) "UNDO" else null,
            duration = if (toast.canUndo) SnackbarDuration.Long else SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed && toast.canUndo) {
            viewModel.performUndo()
        }
        viewModel.clearToast()
    }

    fun copyToClipboard(label: String, text: String, toastMessage: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        viewModel.showToast(toastMessage)
    }

    fun sharePlainText(subject: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }

    val activeSession = state.activeSession
    val exportedMarkdown = remember(activeSession, exportDialogOpen) {
        if (exportDialogOpen) sessionToMarkdown(activeSession) else ""
    }

    Scaffold(
        containerColor = colors.voidBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.voidBg)
                .cyberGridBackdrop(
                    enabled = state.uiPrefs.showGrid,
                    gridLineColor = colors.gridLine,
                    gridDotColor = colors.gridDot
                )
        ) {
            val isWide = maxWidth >= 840.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .then(if (isWide) Modifier.padding(10.dp) else Modifier)
            ) {
                // TOP HEADER BAR
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.panel)
                        .border(2.dp, colors.border)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Brand title (tap 5x to unlock Overclock Chaos Gremlin!)
                    Box(
                        modifier = Modifier
                            .testTag("brand_logo_button")
                            .minimumInteractiveComponentSize()
                            .clickable { viewModel.onBrandTap() },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = if (isWide) stringResource(R.string.brand_full) else stringResource(R.string.brand_short),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.cyan
                        )
                    }

                    if (state.overclockActive) {
                        CyberButton(
                            onClick = { viewModel.toggleOverclock() },
                            variant = CyberButtonVariant.IDLE_CHIP,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            testTag = "overclock_badge"
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = "Overclock active, tap to cool down",
                                tint = colors.amber,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    // Session Switcher Button
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("session_switcher_button")
                            .minimumInteractiveComponentSize()
                            .clickable { sessionSwitcherOpen = true }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = "Switch session",
                            tint = colors.text,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "${activeSession.title} ▾",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!isWide) {
                        CyberButton(
                            onClick = {
                                viewModel.setRailTab(RailTab.SHORTLIST)
                                mobileRailOpen = true
                            },
                            variant = CyberButtonVariant.IDLE_CHIP,
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 5.dp),
                            testTag = "mobile_shortlist_button"
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TrackChanges,
                                contentDescription = "Open shortlist",
                                tint = colors.cyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Text("${state.starredCards.size}", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
                        }

                        CyberButton(
                            onClick = {
                                viewModel.setRailTab(RailTab.GRAVEYARD)
                                mobileRailOpen = true
                            },
                            variant = CyberButtonVariant.CRIMSON,
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 5.dp),
                            testTag = "mobile_graveyard_button"
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Open graveyard",
                                tint = colors.crimson,
                                modifier = Modifier.size(14.dp)
                            )
                            Text("${activeSession.graveyard.size}", style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        CyberButton(
                            onClick = {
                                skillsTargetCard = null
                                skillsSheetOpen = true
                            },
                            variant = CyberButtonVariant.IDLE_CHIP,
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                            testTag = "desktop_skills_button"
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Memory,
                                contentDescription = "Select active skill cartridge",
                                tint = colors.magenta,
                                modifier = Modifier.size(15.dp)
                            )
                            Text("Skill: ${state.activeSkill.badge}", style = MaterialTheme.typography.labelSmall, color = colors.magenta)
                        }
                    }

                    CyberButton(
                        onClick = { optionsOpen = true },
                        variant = if (state.activeProviderHasKey) CyberButtonVariant.IDLE_CHIP else CyberButtonVariant.IDLE_CHIP,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                        testTag = "options_button"
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = "Deck Options",
                            tint = if (state.activeProviderHasKey) colors.green else colors.amber,
                            modifier = Modifier.size(15.dp)
                        )
                        if (isWide) {
                            Text("Options", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    CyberButton(
                        onClick = { exportDialogOpen = true },
                        variant = CyberButtonVariant.IDLE_CHIP,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                        testTag = "export_markdown_button"
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Export session to Markdown",
                            tint = colors.cyan,
                            modifier = Modifier.size(15.dp)
                        )
                        if (isWide) {
                            Text("Export", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
                        }
                    }
                }

                if (isWide) Spacer(modifier = Modifier.height(10.dp))

                // BODY: 2-Column on Tablet/Foldable, Single Column on Phone
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // MAIN WORKSPACE COLUMN
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(
                                if (isWide) {
                                    Modifier
                                        .background(colors.canvas)
                                        .border(2.dp, colors.border)
                                } else Modifier
                            )
                    ) {
                        // Filter, Search & Authoring Toolbar
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.panel)
                                .border(1.dp, colors.border)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    FilterMode.ALL to "All (${activeSession.cards.size})",
                                    FilterMode.STARRED to "★ Starred (${state.starredCards.size})",
                                    FilterMode.ROOTS to "Roots"
                                ).forEach { (mode, label) ->
                                    val selected = state.filterMode == mode
                                    CyberButton(
                                        onClick = { viewModel.setFilterMode(mode) },
                                        variant = if (selected) CyberButtonVariant.ACTIVE_CHIP else CyberButtonVariant.IDLE_CHIP,
                                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                                        testTag = "filter_${mode.name.lowercase()}"
                                    ) {
                                        Text(label, style = MaterialTheme.typography.labelSmall)
                                    }
                                }

                                if (!isWide) {
                                    CyberButton(
                                        onClick = {
                                            skillsTargetCard = null
                                            skillsSheetOpen = true
                                        },
                                        variant = CyberButtonVariant.IDLE_CHIP,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                                        testTag = "mobile_skills_button"
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Memory,
                                            contentDescription = "Skill cartridge",
                                            tint = colors.magenta,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(state.activeSkill.badge, style = MaterialTheme.typography.labelSmall, color = colors.magenta)
                                    }
                                }

                                CyberButton(
                                    onClick = {
                                        manualParentCard = null
                                        manualComposerOpen = true
                                    },
                                    variant = CyberButtonVariant.GREEN,
                                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                                    testTag = "add_manual_idea_button"
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "Add manual idea",
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(stringResource(R.string.add_idea), style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            // Search Input Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = colors.textFaint,
                                    modifier = Modifier.size(16.dp)
                                )
                                CyberTextField(
                                    value = state.searchQuery,
                                    onValueChange = { viewModel.setSearchQuery(it) },
                                    placeholder = stringResource(R.string.search_placeholder),
                                    singleLine = true,
                                    testTag = "search_ideas_input",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            state.activeTag?.let { tag ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Filtered by tag:", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    Text("#$tag", style = MaterialTheme.typography.labelMedium, color = colors.cyan)
                                    CyberButton(
                                        onClick = { viewModel.clearTagFilter() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text("Clear Tag", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        // Active AI Loading Banner
                        state.activeAiStatus?.let { status ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.cyanSoft)
                                    .border(1.dp, colors.cyan.copy(alpha = 0.35f))
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.cyan
                                )
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.cyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                CyberButton(
                                    onClick = { viewModel.cancelActiveAiRequest() },
                                    variant = CyberButtonVariant.CRIMSON,
                                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                                    testTag = "cancel_ai_button"
                                ) {
                                    Text("Cancel", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        // Multi-Select Splice Action Banner
                        if (state.selectedMashupIds.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.magentaSoft)
                                    .border(1.dp, colors.magenta.copy(alpha = 0.5f))
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MergeType,
                                    contentDescription = null,
                                    tint = colors.magenta,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (state.selectedMashupIds.size == 1) {
                                        "1 idea armed (select 1 more to splice)"
                                    } else {
                                        "${state.selectedMashupIds.size} ideas armed for splice"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.text,
                                    modifier = Modifier.weight(1f)
                                )
                                CyberButton(
                                    onClick = { viewModel.clearMashupSelection() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Clear", style = MaterialTheme.typography.labelSmall)
                                }
                                CyberButton(
                                    onClick = { viewModel.executeMashup() },
                                    enabled = !state.isAnyAiBusy && state.selectedMashupIds.size >= 2,
                                    variant = CyberButtonVariant.MAGENTA,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    testTag = "execute_splice_button"
                                ) {
                                    Text("Splice Ideas", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        // Scrollable Idea Tree Canvas
                        val visibleCards = state.visibleCards
                        val cardMeta = state.cardMeta
                        val selectedSet = remember(state.selectedMashupIds) { state.selectedMashupIds.toSet() }

                        if (visibleCards.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier
                                        .widthIn(max = 420.dp)
                                        .pixelShadow(colors.shadow)
                                        .background(colors.cartridge)
                                        .border(2.dp, colors.borderStrong)
                                        .padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = colors.cyan,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Text(
                                        text = if (activeSession.cards.isEmpty()) {
                                            stringResource(R.string.deck_ready_title)
                                        } else {
                                            stringResource(R.string.no_matching_title)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.cyan
                                    )
                                    Text(
                                        text = if (activeSession.cards.isEmpty()) {
                                            stringResource(R.string.deck_ready_body)
                                        } else {
                                            stringResource(R.string.no_matching_body)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textMuted,
                                        textAlign = TextAlign.Center
                                    )
                                    if (activeSession.cards.isNotEmpty()) {
                                        CyberButton(
                                            onClick = { viewModel.resetFilters() },
                                            variant = CyberButtonVariant.ACTIVE_CHIP
                                        ) {
                                            Text(stringResource(R.string.reset_filters), style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("idea_tree_list"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                items(visibleCards, key = { it.id }) { card ->
                                    IdeaCardItem(
                                        card = card,
                                        subtreeCount = cardMeta.subtreeCounts[card.id] ?: 0,
                                        parentTitle = card.parentId?.let { cardMeta.titleById[it] },
                                        isFlatView = state.isFlatView,
                                        compact = state.uiPrefs.compactCards,
                                        activeSkill = state.activeSkill,
                                        allSkills = state.allSkills,
                                        activeTag = state.activeTag,
                                        isSelected = selectedSet.contains(card.id),
                                        isBusy = state.isAnyAiBusy,
                                        onQuickBranch = { c -> viewModel.branchCardWithSkill(c, state.activeSkill) },
                                        onSteeredBranch = { c, sk, note -> viewModel.branchCardWithSkill(c, sk, note) },
                                        onPickSkillBranch = { c ->
                                            skillsTargetCard = c
                                            skillsSheetOpen = true
                                        },
                                        onAddManualChild = { c ->
                                            manualParentCard = c
                                            manualComposerOpen = true
                                        },
                                        onSaveEdit = { id, title, summary, rationale, tags ->
                                            viewModel.saveCardEdit(id, title, summary, rationale, tags)
                                        },
                                        onToggleCollapse = { c -> viewModel.toggleCollapse(c) },
                                        onToggleStar = { c -> viewModel.toggleStar(c) },
                                        onToggleSelectMashup = { c -> viewModel.toggleSelectMashup(c) },
                                        onClickTag = { tag -> viewModel.toggleTagFilter(tag) },
                                        onCopyCard = { c ->
                                            val text = "[${c.skillBadge}] ${c.title}\n${c.summary}" +
                                                if (c.rationale.isNotBlank()) "\nWhy: ${c.rationale}" else ""
                                            copyToClipboard("Idea Card", text, "Copied idea to clipboard.")
                                        },
                                        onBanishCard = { c -> banishTarget = c }
                                    )
                                }
                            }
                        }

                        // API Key Missing Banner
                        if (!state.activeProviderHasKey) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.panelAlt)
                                    .border(1.dp, colors.amber.copy(alpha = 0.5f))
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (state.tuning.provider == AiProvider.OPENROUTER) {
                                        "Add your OpenRouter API key to start sparking ideas."
                                    } else {
                                        "Add your Gemini API key to start sparking ideas."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.text,
                                    modifier = Modifier.weight(1f)
                                )
                                CyberButton(
                                    onClick = { optionsOpen = true },
                                    variant = CyberButtonVariant.ACTIVE_CHIP,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                    testTag = "add_key_banner_button"
                                ) {
                                    Text(stringResource(R.string.add_key_cta), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        // BOTTOM SEED DOCK
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.panel)
                                .border(2.dp, colors.border)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CyberTextField(
                                value = state.seedPromptInput,
                                onValueChange = { viewModel.updateSeedInput(it) },
                                placeholder = stringResource(R.string.seed_placeholder),
                                minLines = 2,
                                maxLines = 4,
                                testTag = "seed_prompt_input"
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CyberButton(
                                    onClick = { viewModel.sharpenSeed() },
                                    enabled = !state.isAnyAiBusy,
                                    variant = CyberButtonVariant.MAGENTA,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    testTag = "sharpen_seed_button"
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (state.isSharpening) stringResource(R.string.sharpening_seed)
                                        else stringResource(R.string.sharpen_seed),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }

                                if (state.previousSeedDraft != null) {
                                    CyberButton(
                                        onClick = { viewModel.revertSeedDraft() },
                                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 8.dp)
                                    ) {
                                        Text("Revert", style = MaterialTheme.typography.labelSmall)
                                    }
                                }

                                if (isWide) {
                                    Text(
                                        text = formatActiveEngineLabel(state.tuning, state.providerKeys),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textFaint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                CyberButton(
                                    onClick = { viewModel.sparkRootIdeas() },
                                    enabled = !state.isAnyAiBusy,
                                    variant = CyberButtonVariant.CYAN,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    testTag = "spark_ideas_button",
                                    modifier = if (isWide) Modifier else Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.CallSplit,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(stringResource(R.string.spark_ideas), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    // PERSISTENT RIGHT WORKSTATION RAIL ON WIDE SCREENS
                    if (isWide) {
                        WorkstationRailPanel(
                            activeTab = state.railTab,
                            onTabChange = { viewModel.setRailTab(it) },
                            starredCards = state.starredCards,
                            graveyard = activeSession.graveyard,
                            brief = activeSession.brief,
                            sessionConstraints = activeSession.sessionConstraints,
                            tuning = state.tuning,
                            isSynthesizing = state.isSynthesizing,
                            onUpdateRatings = { id, r -> viewModel.updateCardRatings(id, r) },
                            onToggleStar = { c -> viewModel.toggleStar(c) },
                            onSynthesizeBrief = { f -> viewModel.synthesizeBrief(f) },
                            onCancelSynthesize = { viewModel.cancelActiveAiRequest() },
                            onClearBrief = { viewModel.clearBrief() },
                            onCopyBrief = { b -> copyBriefToClipboard(b, ::copyToClipboard) },
                            onToggleGraveMute = { id -> viewModel.toggleGraveMute(id) },
                            onReviveGraveEntry = { e -> viewModel.reviveGraveEntry(e) },
                            onPurgeGraveEntry = { id -> viewModel.purgeGraveEntry(id) },
                            onUpdateSessionConstraints = { v -> viewModel.updateSessionConstraints(v) },
                            onUpdateTuning = { t -> viewModel.updateTuningConfig(t) },
                            modifier = Modifier
                                .width(390.dp)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }

    // MOBILE WORKSTATION RAIL BOTTOM SHEET
    if (mobileRailOpen) {
        ModalBottomSheet(
            onDismissRequest = { mobileRailOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RectangleShape,
            containerColor = colors.panel
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(580.dp)
                    .navigationBarsPadding()
            ) {
                WorkstationRailPanel(
                    activeTab = state.railTab,
                    onTabChange = { viewModel.setRailTab(it) },
                    starredCards = state.starredCards,
                    graveyard = activeSession.graveyard,
                    brief = activeSession.brief,
                    sessionConstraints = activeSession.sessionConstraints,
                    tuning = state.tuning,
                    isSynthesizing = state.isSynthesizing,
                    onUpdateRatings = { id, r -> viewModel.updateCardRatings(id, r) },
                    onToggleStar = { c -> viewModel.toggleStar(c) },
                    onSynthesizeBrief = { f -> viewModel.synthesizeBrief(f) },
                    onCancelSynthesize = { viewModel.cancelActiveAiRequest() },
                    onClearBrief = { viewModel.clearBrief() },
                    onCopyBrief = { b -> copyBriefToClipboard(b, ::copyToClipboard) },
                    onToggleGraveMute = { id -> viewModel.toggleGraveMute(id) },
                    onReviveGraveEntry = { e -> viewModel.reviveGraveEntry(e) },
                    onPurgeGraveEntry = { id -> viewModel.purgeGraveEntry(id) },
                    onUpdateSessionConstraints = { v -> viewModel.updateSessionConstraints(v) },
                    onUpdateTuning = { t -> viewModel.updateTuningConfig(t) }
                )
            }
        }
    }

    // SKILLS BOTTOM SHEET
    if (skillsSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = {
                skillsSheetOpen = false
                skillsTargetCard = null
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RectangleShape,
            containerColor = colors.panel
        ) {
            Box(modifier = Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
                SkillsPickerContent(
                    skills = state.allSkills,
                    activeSkill = state.activeSkill,
                    targetCard = skillsTargetCard,
                    onSelectSkill = { skill -> viewModel.selectSkill(skill, skillsTargetCard) },
                    onDeleteCustomSkill = { id -> viewModel.deleteCustomSkill(id) },
                    onOpenForgeDialog = {
                        skillsSheetOpen = false
                        forgeSkillOpen = true
                    },
                    onClose = {
                        skillsSheetOpen = false
                        skillsTargetCard = null
                    }
                )
            }
        }
    }

    // OPTIONS DIALOG
    if (optionsOpen) {
        OptionsDialog(
            prefs = state.uiPrefs,
            tuning = state.tuning,
            providerKeys = state.providerKeys,
            openRouterModels = state.openRouterModels,
            pendingBackup = pendingBackup,
            pendingBackupSummary = pendingBackup?.let { viewModel.summarizeBackup(it) },
            backupError = backupError,
            onDismiss = {
                optionsOpen = false
                pendingBackup = null
                backupError = null
            },
            onUpdateProviderKeys = { viewModel.updateProviderKeys(it) },
            onUpdatePrefs = { viewModel.updateUiPreferences(it) },
            onUpdateTuning = { viewModel.updateTuningConfig(it) },
            onExportBackupJson = {
                val json = viewModel.buildBackupJson()
                sharePlainText("NEURAL//DECK JSON Backup", json)
            },
            onRequestImportBackupJson = {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain"))
            },
            onConfirmImportBackup = { mode ->
                pendingBackup?.let { payload ->
                    viewModel.importBackup(payload, mode)
                    pendingBackup = null
                    backupError = null
                }
            },
            onClearPendingBackup = {
                pendingBackup = null
                backupError = null
            }
        )
    }

    // SESSION SWITCHER DIALOG
    if (sessionSwitcherOpen) {
        SessionSwitcherDialog(
            sessions = state.sessions,
            activeSessionId = activeSession.id,
            onDismiss = { sessionSwitcherOpen = false },
            onSelectSession = { viewModel.selectSession(it) },
            onCreateNew = { createSessionOpen = true },
            onRenameCurrent = { renameSessionOpen = true },
            onDeleteCurrent = { viewModel.deleteCurrentSession() }
        )
    }

    if (createSessionOpen) {
        TextPromptDialog(
            title = "New Brainstorm Session",
            placeholder = "Session codename (e.g. NEXT_GEN_SYNTH)",
            initialValue = "",
            confirmLabel = "Create",
            onDismiss = { createSessionOpen = false },
            onConfirm = { viewModel.createSession(it) }
        )
    }

    if (renameSessionOpen) {
        TextPromptDialog(
            title = "Rename Session",
            placeholder = "Session codename",
            initialValue = activeSession.title,
            confirmLabel = "Save",
            onDismiss = { renameSessionOpen = false },
            onConfirm = { viewModel.renameCurrentSession(it) }
        )
    }

    if (manualComposerOpen) {
        ManualCardDialog(
            parentCard = manualParentCard,
            onDismiss = {
                manualComposerOpen = false
                manualParentCard = null
            },
            onCreate = { parentId, title, summary, rationale, tags ->
                viewModel.createManualCard(parentId, title, summary, rationale, tags)
            }
        )
    }

    banishTarget?.let { target ->
        BanishDialog(
            card = target,
            subtreeCount = state.cardMeta.subtreeCounts[target.id] ?: 0,
            onDismiss = { banishTarget = null },
            onBanish = { card, code, rule -> viewModel.banishCard(card, code, rule) }
        )
    }

    if (forgeSkillOpen) {
        ForgeSkillDialog(
            onDismiss = { forgeSkillOpen = false },
            onForge = { name, badge, instruction -> viewModel.forgeCustomSkill(name, badge, instruction) }
        )
    }

    if (exportDialogOpen) {
        ExportMarkdownDialog(
            sessionTitle = activeSession.title,
            markdown = exportedMarkdown,
            onDismiss = { exportDialogOpen = false },
            onCopy = { copyToClipboard("Markdown Export", exportedMarkdown, "Copied Markdown to clipboard.") },
            onShare = { sharePlainText("NEURAL//DECK · ${activeSession.title}", exportedMarkdown) }
        )
    }

    state.errorDialog?.let { error ->
        DeckErrorDialog(
            error = error,
            onDismiss = { viewModel.dismissError() },
            onOpenOptions = { optionsOpen = true }
        )
    }
}

private fun copyBriefToClipboard(
    brief: SynthesizedBrief,
    copyFn: (String, String, String) -> Unit
) {
    val text = buildString {
        append("# ${brief.title}\n")
        append("> ${brief.verdict}\n\n")
        brief.sections.forEach { sec ->
            append("## ${sec.heading}\n${sec.body}\n\n")
        }
        if (brief.nextActions.isNotEmpty()) {
            append("## Next Actions\n")
            brief.nextActions.forEach { append("- $it\n") }
        }
    }
    copyFn("Decision Brief", text, "Copied decision brief to clipboard.")
}
