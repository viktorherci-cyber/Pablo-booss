package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.KeyboardThemeMode
import com.example.floating_admin_panel.FloatingAdminPanelService
import com.example.report_scanner.ZoneSelectorOverlayService
import com.example.ui.components.SectionHeader
import com.example.ui.components.TacticalCard
import com.example.ui.theme.GraphiteBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.AdminToolsViewModel

@Composable
fun SettingsScreen(
    viewModel: AdminToolsViewModel,
    onOpenPunishments: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenQuickReplies: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val status by viewModel.serviceStatus.collectAsStateWithLifecycle()
    var followTemplateDraft by remember(settings.activeFollowAnswerTemplate) {
        mutableStateOf(settings.activeFollowAnswerTemplate)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Настройки ADMIN TOOLS",
                subtitle = "Сканер, клавиатура и независимая плавающая панель"
            )
        }

        // Section 1: Scanner Settings
        item {
            TacticalCard {
                Text("1. Сканер репортов", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                SettingSwitch("Включить авто-сканер", settings.scannerEnabled) {
                    viewModel.setScannerEnabled(it)
                }
                SettingSwitch("Резервный OCR (ML Kit)", settings.ocrEnabled) {
                    viewModel.updateScannerOptions(ocrEnabled = it)
                }
                SettingSwitch("Защита от повторов", settings.dedupEnabled) {
                    viewModel.updateScannerOptions(dedupEnabled = it)
                }
                SettingSwitch("Показывать отвеченные репорты", settings.showAnsweredReports) {
                    viewModel.updateScannerOptions(showAnswered = it)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (Settings.canDrawOverlays(context)) {
                                ZoneSelectorOverlayService.start(context)
                            } else {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder)
                    ) {
                        Text("Изменить зону", color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = onOpenScanner,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder)
                    ) {
                        Text("Шаблоны Regex", color = TextPrimary)
                    }
                }
            }
        }

        // Section 2: Keyboard Settings
        item {
            TacticalCard {
                Text("2. Admin Keyboard (IME)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))

                Text("Тема оформления", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KeyboardThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.keyboardTheme == mode,
                            onClick = { viewModel.updateKeyboardOptions(theme = mode) },
                            label = { Text(mode.labelRu) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Высота клавиатуры: ${settings.keyboardHeightDp} dp",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Slider(
                    value = settings.keyboardHeightDp.toFloat(),
                    onValueChange = { viewModel.updateKeyboardOptions(heightDp = it.toInt()) },
                    valueRange = 220f..360f
                )

                SettingSwitch("Показывать карточки репортов", settings.keyboardShowReports) {
                    viewModel.updateKeyboardOptions(showReports = it)
                }
                SettingSwitch("Показывать быстрые ответы", settings.keyboardShowQuickReplies) {
                    viewModel.updateKeyboardOptions(showReplies = it)
                }

                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = followTemplateDraft,
                    onValueChange = { followTemplateDraft = it },
                    label = { Text("Текст ответа для «Следить» (/ans)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.updateKeyboardOptions(followTemplate = followTemplateDraft.trim()) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Сохранить текст")
                    }
                    OutlinedButton(
                        onClick = onOpenQuickReplies,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder)
                    ) {
                        Text("Ответы", color = TextPrimary)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder)
                    ) {
                        Text("Включить IME", color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = {
                            context.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder)
                    ) {
                        Text("Выбрать IME", color = TextPrimary)
                    }
                }
            }
        }

        // Section 3: Independent Floating Admin Panel Settings
        item {
            TacticalCard {
                Text("3. Плавающая панель ADMIN", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))

                SettingSwitch("Показывать панель поверх игры", status.floatingPanelRunning) { enable ->
                    if (enable) {
                        if (Settings.canDrawOverlays(context)) {
                            FloatingAdminPanelService.start(context)
                            viewModel.updatePanelOptions(enabled = true)
                        } else {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    } else {
                        FloatingAdminPanelService.stop(context)
                        viewModel.updatePanelOptions(enabled = false)
                    }
                }

                Text(
                    text = "Размер панели: ${settings.panelSizePercent}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Slider(
                    value = settings.panelSizePercent.toFloat(),
                    onValueChange = { viewModel.updatePanelOptions(sizePercent = it.toInt()) },
                    valueRange = 75f..135f
                )

                Text(
                    text = "Прозрачность: ${settings.panelAlphaPercent}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Slider(
                    value = settings.panelAlphaPercent.toFloat(),
                    onValueChange = { viewModel.updatePanelOptions(alphaPercent = it.toInt()) },
                    valueRange = 45f..100f
                )

                SettingSwitch("Компактный режим (ADM)", settings.panelCompactMode) {
                    viewModel.updatePanelOptions(compactMode = it)
                }
                SettingSwitch("Кнопка «Наказать»", settings.panelShowPunish) {
                    viewModel.updatePanelOptions(showPunish = it)
                }
                SettingSwitch("Кнопка «Быстрые наказания»", settings.panelShowQuickPunish) {
                    viewModel.updatePanelOptions(showQuick = it)
                }
                SettingSwitch("Кнопка «Выбрать игрока»", settings.panelShowPlayerPicker) {
                    viewModel.updatePanelOptions(showPlayer = it)
                }
                SettingSwitch("Кнопка «Настройки»", settings.panelShowSettings) {
                    viewModel.updatePanelOptions(showSettings = it)
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onOpenPunishments,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Редактировать нарушения и сроки")
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
