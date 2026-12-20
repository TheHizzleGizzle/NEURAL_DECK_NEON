package com.neuraldeck.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.neuraldeck.app.data.normalizeTag
import com.neuraldeck.app.data.parseTagsInput
import com.neuraldeck.app.model.CreativeSkill
import com.neuraldeck.app.model.IdeaCard
import com.neuraldeck.app.ui.theme.LocalDeckColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IdeaCardItem(
    card: IdeaCard,
    subtreeCount: Int,
    parentTitle: String?,
    isFlatView: Boolean,
    compact: Boolean,
    activeSkill: CreativeSkill,
    allSkills: List<CreativeSkill>,
    activeTag: String?,
    isSelected: Boolean,
    isBusy: Boolean,
    onQuickBranch: (IdeaCard) -> Unit,
    onSteeredBranch: (IdeaCard, CreativeSkill, String) -> Unit,
    onPickSkillBranch: (IdeaCard) -> Unit,
    onAddManualChild: (IdeaCard) -> Unit,
    onSaveEdit: (String, String, String, String, List<String>) -> Unit,
    onToggleCollapse: (IdeaCard) -> Unit,
    onToggleStar: (IdeaCard) -> Unit,
    onToggleSelectMashup: (IdeaCard) -> Unit,
    onClickTag: (String) -> Unit,
    onCopyCard: (IdeaCard) -> Unit,
    onBanishCard: (IdeaCard) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDeckColors.current
    var editing by remember(card.id) { mutableStateOf(false) }
    var editTitle by remember(card.id) { mutableStateOf(card.title) }
    var editSummary by remember(card.id) { mutableStateOf(card.summary) }
    var editRationale by remember(card.id) { mutableStateOf(card.rationale) }
    var editTags by remember(card.id) { mutableStateOf(card.tags.joinToString(", ")) }
    var editError by remember(card.id) { mutableStateOf<String?>(null) }

    var steeringOpen by remember(card.id) { mutableStateOf(false) }
    var steerNote by remember(card.id) { mutableStateOf("") }
    var steerSkillId by remember(card.id, activeSkill.id) { mutableStateOf(activeSkill.id) }
    var steerSkillMenuOpen by remember(card.id) { mutableStateOf(false) }

    val cardBg = when {
        isSelected -> colors.cartridgeSelected
        card.author == "human" -> colors.cartridgeHuman
        else -> colors.cartridge
    }
    val cardBorder = when {
        isSelected -> colors.magenta
        card.author == "human" -> colors.green
        else -> colors.borderStrong
    }
    val shadowColor = if (isSelected) colors.magenta.copy(alpha = 0.25f) else colors.shadow
    val accent = parseHexColor(card.accentColor, colors.cyan)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = if (compact) 8.dp else 10.dp)
            .height(IntrinsicSize.Min)
            .testTag("idea_card_${card.id}")
    ) {
        if (!isFlatView && card.depth > 0) {
            PixelBranchConnector(depth = card.depth, accentHex = card.accentColor)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .pixelShadow(shadowColor, offsetX = 3.dp, offsetY = 3.dp)
                .background(cardBg)
                .border(2.dp, cardBorder)
                .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 8.dp else 10.dp)
        ) {
            // Top Metadata Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(14.dp)
                        .background(accent)
                )
                Text(
                    text = card.skillBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.cyan
                )
                if (card.author == "human") {
                    Text(
                        text = "· Human",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.green
                    )
                }
                if (subtreeCount > 0 && !isFlatView) {
                    CyberButton(
                        onClick = { onToggleCollapse(card) },
                        variant = CyberButtonVariant.IDLE_CHIP,
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
                        testTag = "collapse_branch_${card.id}"
                    ) {
                        Text(
                            text = if (card.collapsed) "+$subtreeCount hidden" else "-$subtreeCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (card.collapsed) colors.amber else colors.textMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                CyberButton(
                    onClick = { onToggleSelectMashup(card) },
                    variant = if (isSelected) CyberButtonVariant.MAGENTA else CyberButtonVariant.IDLE_CHIP,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    testTag = "splice_toggle_${card.id}"
                ) {
                    Text(
                        text = if (isSelected) "✓ Spliced" else "+ Splice",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) colors.magenta else colors.textMuted
                    )
                }

                IconButton(
                    onClick = { onToggleStar(card) },
                    modifier = Modifier.testTag("star_card_${card.id}")
                ) {
                    Icon(
                        imageVector = if (card.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (card.starred) "Unstar ${card.title}" else "Star ${card.title}",
                        tint = if (card.starred) colors.amber else colors.textFaint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (isFlatView && parentTitle != null) {
                Text(
                    text = buildAnnotatedString {
                        append("Branch of ")
                        withStyle(SpanStyle(color = colors.cyan, fontWeight = FontWeight.Bold)) {
                            append(parentTitle)
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (!card.splicedFrom.isNullOrEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .background(colors.magentaSoft)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Fused from: ${card.splicedFrom.joinToString(" + ") { it.title }}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.magentaTextSoft
                    )
                }
            }

            if (!card.steeringNote.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .background(colors.greenSoft)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Steered: \"${card.steeringNote}\"",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.greenTextSoft
                    )
                }
            }

            // Content OR Inline Editor
            if (editing) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Title", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
                    CyberTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        placeholder = "Idea title",
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleSmall
                    )
                    Text("Summary", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
                    CyberTextField(
                        value = editSummary,
                        onValueChange = { editSummary = it },
                        placeholder = "Idea summary",
                        minLines = 3
                    )
                    Text("Rationale (optional)", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
                    CyberTextField(
                        value = editRationale,
                        onValueChange = { editRationale = it },
                        placeholder = "Why this unlocks leverage",
                        singleLine = true
                    )
                    Text("Tags (comma-separated)", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
                    CyberTextField(
                        value = editTags,
                        onValueChange = { editTags = it },
                        placeholder = "AUDIO, FLOW_STATE, ZERO_UI",
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelMedium
                    )
                    editError?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = colors.crimson)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        CyberButton(onClick = { editing = false }) {
                            Text("Cancel", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                        }
                        CyberButton(
                            onClick = {
                                if (editTitle.isBlank() || editSummary.isBlank()) {
                                    editError = "Title and summary are required."
                                } else {
                                    onSaveEdit(card.id, editTitle, editSummary, editRationale, parseTagsInput(editTags))
                                    editing = false
                                    editError = null
                                }
                            },
                            variant = CyberButtonVariant.CYAN
                        ) {
                            Text("Save Changes", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            } else {
                Text(
                    text = card.title,
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    color = colors.text,
                    modifier = Modifier.padding(top = if (compact) 4.dp else 6.dp)
                )

                Text(
                    text = card.summary,
                    style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                    color = colors.textBody,
                    modifier = Modifier.padding(top = 4.dp)
                )

                if (card.rationale.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 7.dp)
                            .background(colors.cyanSoft)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = colors.cyan, fontWeight = FontWeight.Bold)) {
                                    append("Why: ")
                                }
                                append(card.rationale.trim())
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                }

                if (card.tags.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        card.tags.forEach { rawTag ->
                            val norm = normalizeTag(rawTag)
                            val tagActive = activeTag != null && normalizeTag(activeTag) == norm
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onClickTag(norm) },
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = "#$norm",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        textDecoration = if (tagActive) TextDecoration.Underline else TextDecoration.None
                                    ),
                                    color = if (tagActive) colors.cyan else colors.textFaint
                                )
                            }
                        }
                    }
                }
            }

            // Inline Steering Drawer
            if (steeringOpen && !editing) {
                val chosenSkill = allSkills.find { it.id == steerSkillId } ?: activeSkill
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .background(colors.panelAlt)
                        .border(1.dp, colors.border)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Steer next branch",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.cyan
                        )
                        Box {
                            CyberButton(
                                onClick = { steerSkillMenuOpen = true },
                                variant = CyberButtonVariant.IDLE_CHIP,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(chosenSkill.name + " ▾", style = MaterialTheme.typography.labelSmall, color = colors.text)
                            }
                            DropdownMenu(
                                expanded = steerSkillMenuOpen,
                                onDismissRequest = { steerSkillMenuOpen = false }
                            ) {
                                allSkills.forEach { sk ->
                                    DropdownMenuItem(
                                        text = { Text("${sk.name} [${sk.badge}]", style = MaterialTheme.typography.labelMedium) },
                                        onClick = {
                                            steerSkillId = sk.id
                                            steerSkillMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    CyberTextField(
                        value = steerNote,
                        onValueChange = { steerNote = it },
                        placeholder = "e.g. Make it work offline, cut hardware cost, target solo teams...",
                        singleLine = true
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        CyberButton(onClick = { steeringOpen = false }) {
                            Text("Close", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        }
                        CyberButton(
                            onClick = {
                                onSteeredBranch(card, chosenSkill, steerNote.trim())
                                steerNote = ""
                                steeringOpen = false
                            },
                            enabled = !isBusy,
                            variant = CyberButtonVariant.CYAN
                        ) {
                            Text("Run Branch", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Action Bar
            if (!editing) {
                HorizontalDivider(
                    modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
                    thickness = 1.dp,
                    color = colors.border
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CyberButton(
                        onClick = { onQuickBranch(card) },
                        enabled = !isBusy,
                        variant = CyberButtonVariant.ACTIVE_CHIP,
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                        testTag = "quick_branch_${card.id}"
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CallSplit,
                            contentDescription = "Quick branch",
                            modifier = Modifier.size(14.dp)
                        )
                        Text("Branch · ${activeSkill.badge}", style = MaterialTheme.typography.labelSmall)
                    }

                    CyberButton(
                        onClick = {
                            steerSkillId = activeSkill.id
                            steeringOpen = !steeringOpen
                        },
                        variant = if (steeringOpen) CyberButtonVariant.MAGENTA else CyberButtonVariant.IDLE_CHIP,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text("Steer", style = MaterialTheme.typography.labelSmall)
                    }

                    CyberButton(
                        onClick = { onPickSkillBranch(card) },
                        enabled = !isBusy,
                        variant = CyberButtonVariant.IDLE_CHIP,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text("Skills ▾", style = MaterialTheme.typography.labelSmall, color = colors.magenta)
                    }

                    CyberButton(
                        onClick = { onAddManualChild(card) },
                        variant = CyberButtonVariant.IDLE_CHIP,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add manual child idea",
                            tint = colors.green,
                            modifier = Modifier.size(14.dp)
                        )
                        Text("Child", style = MaterialTheme.typography.labelSmall, color = colors.green)
                    }

                    CyberButton(
                        onClick = {
                            editTitle = card.title
                            editSummary = card.summary
                            editRationale = card.rationale
                            editTags = card.tags.joinToString(", ")
                            editError = null
                            steeringOpen = false
                            editing = true
                        },
                        variant = CyberButtonVariant.GHOST,
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit ${card.title}",
                            modifier = Modifier.size(14.dp)
                        )
                        Text("Edit", style = MaterialTheme.typography.labelSmall)
                    }

                    CyberButton(
                        onClick = { onCopyCard(card) },
                        variant = CyberButtonVariant.GHOST,
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy ${card.title}",
                            modifier = Modifier.size(14.dp)
                        )
                        Text("Copy", style = MaterialTheme.typography.labelSmall)
                    }

                    CyberButton(
                        onClick = { onBanishCard(card) },
                        variant = CyberButtonVariant.GHOST,
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 5.dp),
                        testTag = "banish_card_${card.id}"
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Banish ${card.title}",
                            tint = colors.crimson,
                            modifier = Modifier.size(14.dp)
                        )
                        Text("Banish", style = MaterialTheme.typography.labelSmall, color = colors.crimson)
                    }
                }
            }
        }
    }
}
