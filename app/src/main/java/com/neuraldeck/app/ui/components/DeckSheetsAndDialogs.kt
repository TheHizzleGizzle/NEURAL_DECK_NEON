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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.neuraldeck.app.data.parseTagsInput
import com.neuraldeck.app.model.BrainstormSession
import com.neuraldeck.app.model.CreativeSkill
import com.neuraldeck.app.model.IdeaCard
import com.neuraldeck.app.ui.theme.LocalDeckColors
import com.neuraldeck.app.viewmodel.DeckError

@Composable
fun CyberDialogShell(
    title: String,
    onDismiss: () -> Unit,
    accentColor: androidx.compose.ui.graphics.Color? = null,
    content: @Composable () -> Unit
) {
    val colors = LocalDeckColors.current
    val headerAccent = accentColor ?: colors.cyan

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .pixelShadow(colors.shadow, 4.dp, 4.dp)
                .background(colors.panel)
                .border(2.dp, colors.borderStrong)
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = headerAccent,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close $title",
                        tint = colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            HorizontalDivider(color = colors.border, modifier = Modifier.padding(bottom = 12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                content()
            }
        }
    }
}

@Composable
fun SkillsPickerContent(
    skills: List<CreativeSkill>,
    activeSkill: CreativeSkill,
    targetCard: IdeaCard?,
    onSelectSkill: (CreativeSkill) -> Unit,
    onDeleteCustomSkill: (String) -> Unit,
    onOpenForgeDialog: () -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalDeckColors.current
    var confirmDeleteId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Memory,
                contentDescription = null,
                tint = colors.magenta,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (targetCard != null) "Branch With Skill" else "Creative Skill Cartridges",
                style = MaterialTheme.typography.titleMedium,
                color = colors.magenta,
                modifier = Modifier.weight(1f)
            )
            CyberButton(
                onClick = onOpenForgeDialog,
                variant = CyberButtonVariant.MAGENTA,
                testTag = "forge_skill_open_button"
            ) {
                Text("+ Forge", style = MaterialTheme.typography.labelMedium)
            }
        }

        Text(
            text = if (targetCard != null) {
                "Apply a thinking skill to branch \"${targetCard.title}\""
            } else {
                "Choose the default thinking skill used when sparking or quick-branching ideas."
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            skills.forEach { skill ->
                val isCurrent = activeSkill.id == skill.id
                val confirming = confirmDeleteId == skill.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isCurrent) colors.cartridgeSelected else colors.cartridge)
                        .border(2.dp, if (isCurrent) colors.magenta else colors.borderStrong)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                onSelectSkill(skill)
                                onClose()
                            }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("[${skill.badge}]", style = MaterialTheme.typography.labelMedium, color = colors.cyan)
                            Text(skill.name, style = MaterialTheme.typography.titleSmall, color = colors.text)
                        }
                        Text(skill.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                    }

                    if (!skill.builtIn) {
                        if (confirming) {
                            Row(
                                modifier = Modifier
                                    .background(colors.crimsonBg)
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CyberButton(
                                    onClick = { confirmDeleteId = null },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("No", style = MaterialTheme.typography.labelSmall)
                                }
                                CyberButton(
                                    onClick = {
                                        onDeleteCustomSkill(skill.id)
                                        confirmDeleteId = null
                                    },
                                    variant = CyberButtonVariant.CRIMSON,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Delete", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        } else {
                            CyberButton(
                                onClick = { confirmDeleteId = skill.id },
                                variant = CyberButtonVariant.GHOST,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text("Del", style = MaterialTheme.typography.labelSmall, color = colors.crimson)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SessionSwitcherDialog(
    sessions: List<BrainstormSession>,
    activeSessionId: String,
    onDismiss: () -> Unit,
    onSelectSession: (String) -> Unit,
    onCreateNew: () -> Unit,
    onRenameCurrent: () -> Unit,
    onDeleteCurrent: () -> Unit
) {
    val colors = LocalDeckColors.current
    var confirmingDelete by remember { mutableStateOf(false) }
    val current = sessions.find { it.id == activeSessionId }

    CyberDialogShell(title = "Switch Deck Session", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            sessions.forEach { s ->
                val active = s.id == activeSessionId
                CyberButton(
                    onClick = {
                        onSelectSession(s.id)
                        onDismiss()
                    },
                    variant = if (active) CyberButtonVariant.ACTIVE_CHIP else CyberButtonVariant.IDLE_CHIP,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${if (active) "● " else "  "}${s.title} (${s.cards.size} ideas)",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            HorizontalDivider(color = colors.border)

            CyberButton(
                onClick = {
                    onDismiss()
                    onCreateNew()
                },
                variant = CyberButtonVariant.GREEN,
                modifier = Modifier.fillMaxWidth(),
                testTag = "new_session_button"
            ) {
                Text("+ New Blank Session", style = MaterialTheme.typography.labelLarge)
            }

            CyberButton(
                onClick = {
                    onDismiss()
                    onRenameCurrent()
                },
                variant = CyberButtonVariant.IDLE_CHIP,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Rename Current Session", style = MaterialTheme.typography.labelLarge, color = colors.cyan)
            }

            if (sessions.size > 1) {
                if (confirmingDelete) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.crimsonBg)
                            .border(1.dp, colors.crimson)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Delete \"${current?.title}\" and all ${current?.cards?.size ?: 0} idea cards permanently?",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.text
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            CyberButton(onClick = { confirmingDelete = false }) {
                                Text("Cancel", style = MaterialTheme.typography.labelMedium)
                            }
                            CyberButton(
                                onClick = {
                                    onDeleteCurrent()
                                    onDismiss()
                                },
                                variant = CyberButtonVariant.CRIMSON
                            ) {
                                Text("Confirm Delete", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                } else {
                    CyberButton(
                        onClick = { confirmingDelete = true },
                        variant = CyberButtonVariant.CRIMSON,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Delete Current Session", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun TextPromptDialog(
    title: String,
    placeholder: String,
    initialValue: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }

    CyberDialogShell(title = title, onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CyberTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = placeholder,
                singleLine = true,
                textStyle = MaterialTheme.typography.labelLarge
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                CyberButton(onClick = onDismiss) {
                    Text("Cancel", style = MaterialTheme.typography.labelMedium)
                }
                CyberButton(
                    onClick = {
                        onConfirm(value)
                        onDismiss()
                    },
                    variant = CyberButtonVariant.CYAN
                ) {
                    Text(confirmLabel, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun ManualCardDialog(
    parentCard: IdeaCard?,
    onDismiss: () -> Unit,
    onCreate: (parentId: String?, title: String, summary: String, rationale: String, tags: List<String>) -> Unit
) {
    val colors = LocalDeckColors.current
    var title by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var rationale by remember { mutableStateOf("") }
    var tagsRaw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    CyberDialogShell(
        title = if (parentCard != null) "Add Child Idea" else "Add Your Own Idea",
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (parentCard != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.cyanSoft)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Branching under: ${parentCard.title}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.text
                    )
                }
            }

            Text("Idea Title", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
            CyberTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = "e.g. Offline Tactile Focus Timer",
                singleLine = true,
                testTag = "manual_card_title_input"
            )

            Text("Core Mechanic / Summary", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
            CyberTextField(
                value = summary,
                onValueChange = { summary = it },
                placeholder = "Describe how it works in 1-3 crisp sentences...",
                minLines = 3,
                testTag = "manual_card_summary_input"
            )

            Text("Why It Works (optional)", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
            CyberTextField(
                value = rationale,
                onValueChange = { rationale = it },
                placeholder = "What unfair advantage or user insight drives this?",
                singleLine = true
            )

            Text("Tags (comma-separated, optional)", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
            CyberTextField(
                value = tagsRaw,
                onValueChange = { tagsRaw = it },
                placeholder = "HARDWARE, OFFLINE, INDIE",
                singleLine = true
            )

            error?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = colors.crimson)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                CyberButton(onClick = onDismiss) {
                    Text("Cancel", style = MaterialTheme.typography.labelMedium)
                }
                CyberButton(
                    onClick = {
                        if (title.isBlank() || summary.isBlank()) {
                            error = "Please enter both a title and a summary."
                        } else {
                            onCreate(parentCard?.id, title, summary, rationale, parseTagsInput(tagsRaw))
                            onDismiss()
                        }
                    },
                    variant = CyberButtonVariant.GREEN,
                    testTag = "manual_card_submit_button"
                ) {
                    Text("Add to Tree", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

private val BANISH_REASONS = listOf(
    "TOO_CLICHE" to "Too Cliché — Generic or overdone trope",
    "OUT_OF_SCOPE" to "Out of Scope — Too complex or wrong market",
    "WRONG_VIBE" to "Wrong Vibe — Clashes with product vision",
    "DEAD_END" to "Dead End — Flawed unit economics or UX",
    "DELETE_ONLY" to "Silent Delete — Remove without Graveyard rule"
)

@Composable
fun BanishDialog(
    card: IdeaCard,
    subtreeCount: Int,
    onDismiss: () -> Unit,
    onBanish: (IdeaCard, String, String) -> Unit
) {
    val colors = LocalDeckColors.current
    var customNote by remember(card.id) { mutableStateOf("") }

    CyberDialogShell(title = "Banish to Graveyard", onDismiss = onDismiss, accentColor = colors.crimson) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Idea: ${card.title}",
                style = MaterialTheme.typography.titleSmall,
                color = colors.text
            )

            if (subtreeCount > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.amberBg)
                        .border(1.dp, colors.amber)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "This will also remove $subtreeCount child idea${if (subtreeCount == 1) "" else "s"} beneath this node. Banishing saves the entire branch in the Graveyard so you can revive it intact later.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.text
                    )
                }
            }

            Text("Anti-Pattern Rule (optional)", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
            CyberTextField(
                value = customNote,
                onValueChange = { customNote = it },
                placeholder = "Optional custom anti-pattern rule for the AI to avoid...",
                minLines = 2
            )

            BANISH_REASONS.forEach { (code, label) ->
                CyberButton(
                    onClick = {
                        onBanish(card, code, customNote.trim())
                        onDismiss()
                    },
                    variant = if (code == "DELETE_ONLY") CyberButtonVariant.IDLE_CHIP else CyberButtonVariant.CRIMSON,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth())
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                CyberButton(onClick = onDismiss) {
                    Text("Cancel", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun ForgeSkillDialog(
    onDismiss: () -> Unit,
    onForge: (String, String, String) -> Unit
) {
    val colors = LocalDeckColors.current
    var name by remember { mutableStateOf("") }
    var badge by remember { mutableStateOf("") }
    var instruction by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    CyberDialogShell(title = "Forge Custom Skill", onDismiss = onDismiss, accentColor = colors.magenta) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Skill Name", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
            CyberTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = "e.g. Sci-Fi Worldbuilder",
                singleLine = true
            )

            Text("Short Badge (optional)", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
            CyberTextField(
                value = badge,
                onValueChange = { badge = it },
                placeholder = "e.g. SCI_FI",
                singleLine = true
            )

            Text("System Instruction", style = MaterialTheme.typography.labelSmall, color = colors.cyan)
            CyberTextField(
                value = instruction,
                onValueChange = { instruction = it },
                placeholder = "How should AI mutate or branch ideas with this skill?",
                minLines = 3
            )

            error?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = colors.crimson)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                CyberButton(onClick = onDismiss) {
                    Text("Cancel", style = MaterialTheme.typography.labelMedium)
                }
                CyberButton(
                    onClick = {
                        if (name.isBlank() || instruction.isBlank()) {
                            error = "Skill name and instruction are required."
                        } else {
                            onForge(name, badge, instruction)
                            onDismiss()
                        }
                    },
                    variant = CyberButtonVariant.CYAN
                ) {
                    Text("Forge Skill", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun ExportMarkdownDialog(
    sessionTitle: String,
    markdown: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
    val colors = LocalDeckColors.current
    CyberDialogShell(title = "Export Markdown · $sessionTitle", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .background(colors.inputBg)
                    .border(1.5.dp, colors.borderStrong)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp)
            ) {
                Text(
                    text = markdown,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textBody
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                CyberButton(onClick = onDismiss) {
                    Text("Close", style = MaterialTheme.typography.labelMedium)
                }
                CyberButton(onClick = onCopy, variant = CyberButtonVariant.ACTIVE_CHIP) {
                    Text("Copy", style = MaterialTheme.typography.labelMedium)
                }
                CyberButton(onClick = onShare, variant = CyberButtonVariant.CYAN) {
                    Text("Share .md", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun DeckErrorDialog(
    error: DeckError,
    onDismiss: () -> Unit,
    onOpenOptions: () -> Unit
) {
    val colors = LocalDeckColors.current
    CyberDialogShell(title = error.title, onDismiss = onDismiss, accentColor = colors.crimson) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = error.details,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.text
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                CyberButton(onClick = onDismiss) {
                    Text("Dismiss", style = MaterialTheme.typography.labelMedium)
                }
                if (error.isAuthError) {
                    CyberButton(
                        onClick = {
                            onDismiss()
                            onOpenOptions()
                        },
                        variant = CyberButtonVariant.CYAN
                    ) {
                        Text("Open AI Setup", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
