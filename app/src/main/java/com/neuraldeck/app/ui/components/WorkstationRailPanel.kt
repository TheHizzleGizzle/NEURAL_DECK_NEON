package com.neuraldeck.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neuraldeck.app.ai.GEMINI_PRESETS
import com.neuraldeck.app.data.classifyQuadrant
import com.neuraldeck.app.model.AiProvider
import com.neuraldeck.app.model.BriefFormat
import com.neuraldeck.app.model.DeckTuningConfig
import com.neuraldeck.app.model.DivergenceLevel
import com.neuraldeck.app.model.GraveyardEntry
import com.neuraldeck.app.model.IdeaCard
import com.neuraldeck.app.model.IdeaRatings
import com.neuraldeck.app.model.QuadrantLabel
import com.neuraldeck.app.model.RailTab
import com.neuraldeck.app.model.ReasoningPreset
import com.neuraldeck.app.model.SynthesizedBrief
import com.neuraldeck.app.ui.theme.LocalDeckColors

@Composable
fun WorkstationRailPanel(
    activeTab: RailTab,
    onTabChange: (RailTab) -> Unit,
    starredCards: List<IdeaCard>,
    graveyard: List<GraveyardEntry>,
    brief: SynthesizedBrief?,
    sessionConstraints: String,
    tuning: DeckTuningConfig,
    isSynthesizing: Boolean,
    onUpdateRatings: (String, IdeaRatings) -> Unit,
    onToggleStar: (IdeaCard) -> Unit,
    onSynthesizeBrief: (BriefFormat) -> Unit,
    onCancelSynthesize: () -> Unit,
    onClearBrief: () -> Unit,
    onCopyBrief: (SynthesizedBrief) -> Unit,
    onToggleGraveMute: (String) -> Unit,
    onReviveGraveEntry: (GraveyardEntry) -> Unit,
    onPurgeGraveEntry: (String) -> Unit,
    onUpdateSessionConstraints: (String) -> Unit,
    onUpdateTuning: (DeckTuningConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDeckColors.current
    var briefFormat by remember { mutableStateOf(BriefFormat.MVP_48H) }
    var confirmPurgeId by remember { mutableStateOf<String?>(null) }
    val activeGuardrailCount = graveyard.count { it.activeInPrompts }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.panel)
            .border(2.dp, colors.border)
    ) {
        // 3-Tab Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.panelAlt)
                .border(1.dp, colors.border)
        ) {
            RailTabButton(
                label = "Shortlist (${starredCards.size})",
                icon = Icons.Filled.TrackChanges,
                selected = activeTab == RailTab.SHORTLIST,
                activeColor = colors.cyan,
                activeBg = colors.tabShortlistBg,
                onClick = { onTabChange(RailTab.SHORTLIST) },
                testTag = "rail_tab_shortlist",
                modifier = Modifier.weight(1f)
            )
            RailTabButton(
                label = "Grave (${graveyard.size})",
                icon = Icons.Filled.DeleteSweep,
                selected = activeTab == RailTab.GRAVEYARD,
                activeColor = colors.crimson,
                activeBg = colors.tabGraveBg,
                onClick = { onTabChange(RailTab.GRAVEYARD) },
                testTag = "rail_tab_graveyard",
                modifier = Modifier.weight(1f)
            )
            RailTabButton(
                label = "Context",
                icon = Icons.Filled.Tune,
                selected = activeTab == RailTab.TUNING,
                activeColor = colors.green,
                activeBg = colors.tabTuningBg,
                onClick = { onTabChange(RailTab.TUNING) },
                testTag = "rail_tab_context",
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (activeTab) {
                RailTab.SHORTLIST -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Convergence Shortlist",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.cyan
                        )
                        Text(
                            text = "Rate your starred finalists on Impact and Effort, then distill them into a shippable decision brief.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }

                    if (starredCards.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.inputBg)
                                .border(1.5.dp, colors.borderStrong)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "No finalists starred yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.text
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Tap the star icon on promising idea cards in the tree to build your shortlist here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        starredCards.forEach { card ->
                            val currentRatings = card.ratings ?: IdeaRatings(impact = 3, effort = 3)
                            val quad = classifyQuadrant(card.ratings)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.subcard)
                                    .border(1.dp, colors.border)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = card.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.text,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (quad != null) {
                                                val qColor = when (quad) {
                                                    QuadrantLabel.QUICK_WIN -> colors.green
                                                    QuadrantLabel.BIG_BET -> colors.cyan
                                                    QuadrantLabel.INCREMENTAL -> colors.amber
                                                    QuadrantLabel.RECONSIDER -> colors.crimson
                                                }
                                                Text(
                                                    text = "· ${quad.label}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = qColor
                                                )
                                            }
                                        }
                                        Text(
                                            text = card.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { onToggleStar(card) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = "Remove ${card.title} from shortlist",
                                            tint = colors.amber,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                HorizontalDivider(color = colors.border)

                                RatingScaleRow(
                                    label = "Impact",
                                    selectedValue = card.ratings?.impact,
                                    activeBg = colors.green,
                                    activeText = if (colors.isDark) colors.cyanBtnText else Color.White,
                                    onSelect = { n ->
                                        onUpdateRatings(card.id, currentRatings.copy(impact = n))
                                    }
                                )
                                RatingScaleRow(
                                    label = "Effort",
                                    selectedValue = card.ratings?.effort,
                                    activeBg = colors.amber,
                                    activeText = if (colors.isDark) colors.cyanBtnText else Color.White,
                                    onSelect = { n ->
                                        onUpdateRatings(card.id, currentRatings.copy(effort = n))
                                    }
                                )
                            }
                        }

                        // Brief Synthesis Box
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.panelAlt)
                                .border(1.dp, colors.border)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Synthesize Decision Brief",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.text
                            )
                            Text(
                                text = "Combines ${starredCards.size} starred finalist${if (starredCards.size == 1) "" else "s"}, ratings, and $activeGuardrailCount active Graveyard guardrail${if (activeGuardrailCount == 1) "" else "s"}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BriefFormat.entries.forEach { fmt ->
                                    val selected = briefFormat == fmt
                                    CyberButton(
                                        onClick = { briefFormat = fmt },
                                        variant = if (selected) CyberButtonVariant.ACTIVE_CHIP else CyberButtonVariant.IDLE_CHIP,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = fmt.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CyberButton(
                                    onClick = { onSynthesizeBrief(briefFormat) },
                                    enabled = !isSynthesizing,
                                    variant = CyberButtonVariant.CYAN,
                                    testTag = "synthesize_brief_button",
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (isSynthesizing) "Synthesizing..." else "Synthesize Action Brief",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                if (isSynthesizing) {
                                    CyberButton(
                                        onClick = onCancelSynthesize,
                                        variant = CyberButtonVariant.CRIMSON
                                    ) {
                                        Text("Cancel", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }

                    // Rendered Decision Brief
                    if (brief != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pixelShadow(colors.shadow)
                                .background(colors.cartridge)
                                .border(2.dp, colors.borderStrong)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Decision Brief", style = MaterialTheme.typography.labelSmall, color = colors.green)
                                    Text(brief.title, style = MaterialTheme.typography.titleMedium, color = colors.text)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    CyberButton(
                                        onClick = { onCopyBrief(brief) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text("Copy", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
                                    }
                                    CyberButton(
                                        onClick = onClearBrief,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text("Clear", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.greenSoft)
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = brief.verdict,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = colors.text
                                )
                            }

                            brief.sections.forEach { sec ->
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(sec.heading, style = MaterialTheme.typography.labelLarge, color = colors.cyan)
                                    Text(sec.body, style = MaterialTheme.typography.bodySmall, color = colors.textBody)
                                }
                            }

                            if (brief.nextActions.isNotEmpty()) {
                                HorizontalDivider(color = colors.border)
                                Text("Next Actions", style = MaterialTheme.typography.labelLarge, color = colors.amber)
                                brief.nextActions.forEach { action ->
                                    Text("• $action", style = MaterialTheme.typography.bodySmall, color = colors.textBody)
                                }
                            }
                        }
                    }
                }

                RailTab.GRAVEYARD -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Idea Graveyard · Negative Memory",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.crimson
                        )
                        Text(
                            text = "$activeGuardrailCount active guardrail${if (activeGuardrailCount == 1) " automatically steers" else "s automatically steer"} AI away from rejected tropes across every branch and brief.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }

                    if (graveyard.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.inputBg)
                                .border(1.5.dp, colors.borderStrong)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Graveyard is empty", style = MaterialTheme.typography.titleSmall, color = colors.textMuted)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Banish weak or cliché ideas from the tree to lock in anti-pattern guardrails.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textFaint,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        graveyard.forEach { entry ->
                            val childCount = entry.archivedSubtree?.size ?: 0
                            val confirming = confirmPurgeId == entry.id
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.graveCard)
                                    .border(1.dp, colors.graveBorder)
                                    .padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(entry.reasonTag, style = MaterialTheme.typography.labelSmall, color = colors.crimson)
                                    Text(
                                        text = if (entry.activeInPrompts) "Active" else "Muted",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (entry.activeInPrompts) colors.green else colors.textFaint
                                    )
                                }

                                entry.archivedCard?.let { archived ->
                                    Text(
                                        text = archived.title + if (childCount > 0) " (+$childCount child${if (childCount == 1) "" else "ren"})" else "",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.text
                                    )
                                }

                                Text(entry.antiPatternRule, style = MaterialTheme.typography.bodySmall, color = colors.textBody)

                                if (confirming) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(colors.crimsonBg)
                                            .border(1.dp, colors.crimson)
                                            .padding(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Purge permanently?", style = MaterialTheme.typography.labelSmall, color = colors.crimson)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            CyberButton(
                                                onClick = { confirmPurgeId = null },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text("Cancel", style = MaterialTheme.typography.labelSmall)
                                            }
                                            CyberButton(
                                                onClick = {
                                                    onPurgeGraveEntry(entry.id)
                                                    confirmPurgeId = null
                                                },
                                                variant = CyberButtonVariant.CRIMSON,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text("Confirm", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        CyberButton(
                                            onClick = { onToggleGraveMute(entry.id) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = if (entry.activeInPrompts) "Mute Rule" else "Enable Rule",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.cyan
                                            )
                                        }
                                        if (entry.archivedCard != null) {
                                            CyberButton(
                                                onClick = { onReviveGraveEntry(entry) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = if (childCount > 0) "Revive (${childCount + 1})" else "Revive",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.green
                                                )
                                            }
                                        }
                                        CyberButton(
                                            onClick = { confirmPurgeId = entry.id },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Purge", style = MaterialTheme.typography.labelSmall, color = colors.crimson)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                RailTab.TUNING -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Session Context & Tuning", style = MaterialTheme.typography.titleSmall, color = colors.green)
                        Text(
                            text = "Shape every spark, branch, splice, and decision brief without repeating yourself.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Session Constraints & Target Audience", style = MaterialTheme.typography.labelLarge, color = colors.cyan)
                        Text("Applies to this session only (budget, tech stack, vibe, hard rules).", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                        CyberTextField(
                            value = sessionConstraints,
                            onValueChange = onUpdateSessionConstraints,
                            placeholder = "e.g. Weekend build, offline-first mobile app, no account wall...",
                            minLines = 3
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Global Persona & Defaults", style = MaterialTheme.typography.labelLarge, color = colors.cyan)
                        Text("Carried across all sessions on this device.", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                        CyberTextField(
                            value = tuning.globalContext,
                            onValueChange = { onUpdateTuning(tuning.copy(globalContext = it)) },
                            placeholder = "e.g. Solo indie founder, prefer crisp consumer UX",
                            minLines = 2
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Divergence Style", style = MaterialTheme.typography.labelLarge, color = colors.cyan)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                Triple(DivergenceLevel.GROUNDED, "Grounded", "Pragmatic"),
                                Triple(DivergenceLevel.BALANCED, "Balanced", "Concrete"),
                                Triple(DivergenceLevel.WILD, "Wild", "Lateral")
                            ).forEach { (level, label, desc) ->
                                val selected = tuning.divergence == level
                                CyberButton(
                                    onClick = { onUpdateTuning(tuning.copy(divergence = level)) },
                                    variant = if (selected) CyberButtonVariant.ACTIVE_CHIP else CyberButtonVariant.IDLE_CHIP,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(label, style = MaterialTheme.typography.labelMedium)
                                        Text(desc, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    }
                                }
                            }
                        }
                    }

                    if (tuning.provider == AiProvider.GEMINI) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Reasoning Depth", style = MaterialTheme.typography.labelLarge, color = colors.cyan)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    ReasoningPreset.FAST to "Fast",
                                    ReasoningPreset.BALANCED to "Balanced",
                                    ReasoningPreset.DEEP to "Deep"
                                ).forEach { (preset, label) ->
                                    val selected = tuning.reasoningPreset == preset
                                    val presetInfo = GEMINI_PRESETS[preset]
                                    CyberButton(
                                        onClick = { onUpdateTuning(tuning.copy(reasoningPreset = preset)) },
                                        variant = if (selected) CyberButtonVariant.ACTIVE_CHIP else CyberButtonVariant.IDLE_CHIP,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(label, style = MaterialTheme.typography.labelMedium)
                                            Text(
                                                text = presetInfo?.label?.replace("Gemini ", "G") ?: "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RailTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    activeColor: Color,
    activeBg: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalDeckColors.current
    Box(
        modifier = modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .background(if (selected) activeBg else Color.Transparent)
            .then(
                if (selected) Modifier.border(1.5.dp, activeColor) else Modifier
            )
            .padding(horizontal = 6.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) activeColor else colors.textMuted,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) activeColor else colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RatingScaleRow(
    label: String,
    selectedValue: Int?,
    activeBg: Color,
    activeText: Color,
    onSelect: (Int) -> Unit
) {
    val colors = LocalDeckColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..5).forEach { n ->
                val isSelected = selectedValue == n
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onSelect(n) }
                        .background(if (isSelected) activeBg else colors.panelAlt)
                        .border(1.dp, if (isSelected) activeBg else colors.borderStrong)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$n",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) activeText else colors.textMuted
                    )
                }
            }
        }
    }
}
