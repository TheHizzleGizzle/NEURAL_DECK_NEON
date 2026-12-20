package com.neuraldeck.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neuraldeck.app.ai.FEATURED_OPENROUTER_MODELS
import com.neuraldeck.app.ai.getGeminiPresetInfo
import com.neuraldeck.app.ai.getKeyPrefixWarning
import com.neuraldeck.app.data.BackupImportMode
import com.neuraldeck.app.data.BackupSummary
import com.neuraldeck.app.data.DeckBackupPayload
import com.neuraldeck.app.model.AiProvider
import com.neuraldeck.app.model.DeckTuningConfig
import com.neuraldeck.app.model.OpenRouterModelInfo
import com.neuraldeck.app.model.ProviderKeys
import com.neuraldeck.app.model.ReasoningPreset
import com.neuraldeck.app.model.ThemeMode
import com.neuraldeck.app.model.UiPreferences
import com.neuraldeck.app.ui.theme.LocalDeckColors

@Composable
fun OptionsDialog(
    prefs: UiPreferences,
    tuning: DeckTuningConfig,
    providerKeys: ProviderKeys,
    openRouterModels: List<OpenRouterModelInfo>,
    pendingBackup: DeckBackupPayload?,
    pendingBackupSummary: BackupSummary?,
    backupError: String?,
    onDismiss: () -> Unit,
    onUpdateProviderKeys: (ProviderKeys) -> Unit,
    onUpdatePrefs: (UiPreferences) -> Unit,
    onUpdateTuning: (DeckTuningConfig) -> Unit,
    onExportBackupJson: () -> Unit,
    onRequestImportBackupJson: () -> Unit,
    onConfirmImportBackup: (BackupImportMode) -> Unit,
    onClearPendingBackup: () -> Unit
) {
    val colors = LocalDeckColors.current
    var modelSearch by remember { mutableStateOf("") }

    val filteredModels = remember(modelSearch, openRouterModels) {
        val q = modelSearch.trim().lowercase()
        val src = openRouterModels.ifEmpty { FEATURED_OPENROUTER_MODELS }
        if (q.isEmpty()) src.take(24)
        else src.filter { it.id.lowercase().contains(q) || it.name.lowercase().contains(q) }.take(24)
    }

    CyberDialogShell(title = "Options", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // 1. AI Engine & Model Selection (BYOK)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("AI Engine & Model Selection", style = MaterialTheme.typography.titleSmall, color = colors.text)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProviderSelectorCard(
                        title = "Gemini",
                        subtitle = "Your Google AI Studio key",
                        selected = tuning.provider == AiProvider.GEMINI,
                        onClick = { onUpdateTuning(tuning.copy(provider = AiProvider.GEMINI)) },
                        testTag = "provider_gemini",
                        modifier = Modifier.weight(1f)
                    )
                    ProviderSelectorCard(
                        title = "OpenRouter",
                        subtitle = "Your key, any model",
                        selected = tuning.provider == AiProvider.OPENROUTER,
                        onClick = { onUpdateTuning(tuning.copy(provider = AiProvider.OPENROUTER)) },
                        testTag = "provider_openrouter",
                        modifier = Modifier.weight(1f)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.panelAlt)
                        .border(1.dp, colors.border)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (tuning.provider == AiProvider.GEMINI) {
                        ApiKeySection(
                            provider = AiProvider.GEMINI,
                            label = "Gemini API Key",
                            value = providerKeys.geminiApiKey,
                            placeholder = "AIza...",
                            getKeyUrl = "https://aistudio.google.com/apikey",
                            getKeyLabel = "Get a free key at aistudio.google.com/apikey",
                            onChange = { onUpdateProviderKeys(providerKeys.copy(geminiApiKey = it.trim())) }
                        )
                        Text(
                            text = "Uses ${getGeminiPresetInfo(ReasoningPreset.BALANCED).label} (or ${getGeminiPresetInfo(ReasoningPreset.FAST).label} in Fast mode). Switch to OpenRouter to use Claude, GPT, DeepSeek, or Llama.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    } else {
                        ApiKeySection(
                            provider = AiProvider.OPENROUTER,
                            label = "OpenRouter API Key",
                            value = providerKeys.openRouterApiKey,
                            placeholder = "sk-or-v1-...",
                            getKeyUrl = "https://openrouter.ai/keys",
                            getKeyLabel = "Get a key at openrouter.ai/keys",
                            onChange = { onUpdateProviderKeys(providerKeys.copy(openRouterApiKey = it.trim())) }
                        )

                        HorizontalDivider(color = colors.border)
                        Text("Popular Models", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        FEATURED_OPENROUTER_MODELS.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                pair.forEach { m ->
                                    val selected = tuning.openRouterModel == m.id
                                    CyberButton(
                                        onClick = { onUpdateTuning(tuning.copy(openRouterModel = m.id)) },
                                        variant = if (selected) CyberButtonVariant.ACTIVE_CHIP else CyberButtonVariant.IDLE_CHIP,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = m.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (m.isFree) {
                                            Text("FREE", style = MaterialTheme.typography.labelSmall, color = colors.green)
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Model Catalog (${openRouterModels.size} available)",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                        CyberTextField(
                            value = modelSearch,
                            onValueChange = { modelSearch = it },
                            placeholder = "Filter models (claude, gpt, deepseek, llama)...",
                            singleLine = true
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 160.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            filteredModels.forEach { m ->
                                val active = tuning.openRouterModel == m.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clickable { onUpdateTuning(tuning.copy(openRouterModel = m.id)) }
                                        .background(if (active) colors.chipActiveBg else colors.inputBg)
                                        .border(1.dp, if (active) colors.cyan else colors.border)
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = m.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) colors.cyan else colors.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (m.isFree) {
                                        Text("FREE", style = MaterialTheme.typography.labelSmall, color = colors.green)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.border)

            // 2. Appearance
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Appearance", style = MaterialTheme.typography.titleSmall, color = colors.text)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProviderSelectorCard(
                        title = "Dark Mode",
                        subtitle = "Midnight cyber-deck",
                        selected = prefs.theme == ThemeMode.DARK,
                        onClick = { onUpdatePrefs(prefs.copy(theme = ThemeMode.DARK)) },
                        testTag = "theme_dark",
                        modifier = Modifier.weight(1f)
                    )
                    ProviderSelectorCard(
                        title = "Light Mode",
                        subtitle = "Daylight blueprint",
                        selected = prefs.theme == ThemeMode.LIGHT,
                        onClick = { onUpdatePrefs(prefs.copy(theme = ThemeMode.LIGHT)) },
                        testTag = "theme_light",
                        modifier = Modifier.weight(1f)
                    )
                }

                ToggleOptionRow(
                    title = "Dot-Grid Backdrop",
                    subtitle = "Show pixel drafting grid behind panels",
                    checked = prefs.showGrid,
                    onToggle = { onUpdatePrefs(prefs.copy(showGrid = !prefs.showGrid)) }
                )

                ToggleOptionRow(
                    title = "Compact Idea Cards",
                    subtitle = "Tighter card spacing for larger idea trees",
                    checked = prefs.compactCards,
                    onToggle = { onUpdatePrefs(prefs.copy(compactCards = !prefs.compactCards)) }
                )
            }

            HorizontalDivider(color = colors.border)

            // 3. Local Data Backup & Restore
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Local Data Backup & Restore", style = MaterialTheme.typography.titleSmall, color = colors.text)
                Text(
                    text = "Transfer sessions & custom skills between devices as JSON (API keys are never included).",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CyberButton(
                        onClick = onRequestImportBackupJson,
                        variant = CyberButtonVariant.IDLE_CHIP,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Import JSON", style = MaterialTheme.typography.labelMedium, color = colors.green)
                    }
                    CyberButton(
                        onClick = onExportBackupJson,
                        variant = CyberButtonVariant.ACTIVE_CHIP,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Share JSON", style = MaterialTheme.typography.labelMedium)
                    }
                }

                backupError?.let {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.crimsonBg)
                            .border(1.dp, colors.crimson)
                            .padding(8.dp)
                    ) {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = colors.crimson)
                    }
                }

                if (pendingBackup != null && pendingBackupSummary != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.panelAlt)
                            .border(1.5.dp, colors.cyan)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Ready to Import Backup", style = MaterialTheme.typography.labelLarge, color = colors.cyan)
                        Text(
                            text = "${pendingBackupSummary.sessionCount} sessions · ${pendingBackupSummary.cardCount} ideas · ${pendingBackupSummary.customSkillCount} custom skills",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.text
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CyberButton(
                                onClick = { onConfirmImportBackup(BackupImportMode.MERGE) },
                                variant = CyberButtonVariant.GREEN
                            ) {
                                Text("Merge (Safe)", style = MaterialTheme.typography.labelSmall)
                            }
                            CyberButton(
                                onClick = { onConfirmImportBackup(BackupImportMode.REPLACE) },
                                variant = CyberButtonVariant.CRIMSON
                            ) {
                                Text("Replace All", style = MaterialTheme.typography.labelSmall)
                            }
                            CyberButton(onClick = onClearPendingBackup) {
                                Text("Cancel", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                CyberButton(onClick = onDismiss, variant = CyberButtonVariant.CYAN) {
                    Text("Done", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ProviderSelectorCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalDeckColors.current
    Column(
        modifier = modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .background(if (selected) colors.chipActiveBg else colors.chipIdleBg)
            .border(1.5.dp, if (selected) colors.cyan else colors.border)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.cyan else colors.text
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ApiKeySection(
    provider: AiProvider,
    label: String,
    value: String,
    placeholder: String,
    getKeyUrl: String,
    getKeyLabel: String,
    onChange: (String) -> Unit
) {
    val colors = LocalDeckColors.current
    val context = LocalContext.current
    var reveal by remember { mutableStateOf(false) }
    val prefixWarning = getKeyPrefixWarning(provider, value)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = colors.text)
            Text(
                text = if (value.isNotBlank()) "Key saved" else "No key",
                style = MaterialTheme.typography.labelSmall,
                color = if (value.isNotBlank()) colors.green else colors.amber
            )
        }

        CyberTextField(
            value = value,
            onValueChange = onChange,
            placeholder = placeholder,
            singleLine = true,
            visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
            textStyle = MaterialTheme.typography.labelLarge,
            testTag = "api_key_input_${provider.name.lowercase()}"
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CyberButton(
                onClick = { reveal = !reveal },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(if (reveal) "Hide" else "Show", style = MaterialTheme.typography.labelSmall)
            }
            if (value.isNotBlank()) {
                CyberButton(
                    onClick = { onChange("") },
                    variant = CyberButtonVariant.CRIMSON,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("Clear", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (prefixWarning != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.amberBg)
                    .border(1.dp, colors.amber)
                    .padding(8.dp)
            ) {
                Text(prefixWarning, style = MaterialTheme.typography.bodySmall, color = colors.amber)
            }
        }

        Text(
            text = "Saved privately on this device (never in backups) and sent only to the provider.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted
        )

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(getKeyUrl)))
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = getKeyLabel,
                style = MaterialTheme.typography.labelMedium.copy(textDecoration = TextDecoration.Underline),
                color = colors.cyan
            )
        }
    }
}

@Composable
private fun ToggleOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val colors = LocalDeckColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.panelAlt)
            .border(1.dp, colors.border)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = colors.text)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
        }
        CyberButton(
            onClick = onToggle,
            variant = if (checked) CyberButtonVariant.ACTIVE_CHIP else CyberButtonVariant.IDLE_CHIP,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(if (checked) "On" else "Off", style = MaterialTheme.typography.labelMedium)
        }
    }
}
