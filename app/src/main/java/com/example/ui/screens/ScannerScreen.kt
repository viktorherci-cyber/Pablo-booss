package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PatternConfig
import com.example.report_detection.ReportDetector
import com.example.report_scanner.MediaProjectionPermissionActivity
import com.example.report_scanner.ReportScannerService
import com.example.report_scanner.ZoneSelectorOverlayService
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.TacticalCard
import com.example.ui.theme.AdminBlue
import com.example.ui.theme.AdminBlueBright
import com.example.ui.theme.GraphiteBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusRed
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.AdminToolsViewModel

@Composable
fun ScannerScreen(viewModel: AdminToolsViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val status by viewModel.serviceStatus.collectAsStateWithLifecycle()
    val parserResult by viewModel.parserTestResult.collectAsStateWithLifecycle()

    var testLine by remember { mutableStateOf("") }
    var showRegexEditor by remember { mutableStateOf(false) }

    var patReport by remember(settings.patterns) { mutableStateOf(settings.patterns.reportNodePattern) }
    var patAdmChat by remember(settings.patterns) { mutableStateOf(settings.patterns.admChatPattern) }
    var patAdmPrefix by remember(settings.patterns) { mutableStateOf(settings.patterns.admPrefixPattern) }
    var patGameLine by remember(settings.patterns) { mutableStateOf(settings.patterns.gameLinePattern) }
    var patNumber by remember(settings.patterns) { mutableStateOf(settings.patterns.standaloneNumberPattern) }
    var patCount by remember(settings.patterns) { mutableStateOf(settings.patterns.reportCountPattern) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Сканер репортов",
                subtitle = "AccessibilityService (основной) + MediaProjection ML Kit OCR (резервный)"
            )
        }

        // Zone Preview & Overlay Launcher
        item {
            TacticalCard(borderColor = AdminBlue.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Зона сканирования", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    StatusBadge(
                        label = if (settings.scanZone != null) "Сохранена" else "Не задана",
                        active = settings.scanZone != null
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                // Scaled visual schematic of saved zone
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(118.dp)
                ) {
                    drawRoundRect(
                        color = ObsidianBg,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(16f, 16f)
                    )
                    drawRoundRect(
                        color = GraphiteBorder,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(16f, 16f),
                        style = Stroke(width = 2f)
                    )
                    val z = settings.scanZone
                    val left = (z?.normX ?: 0.05f) * size.width
                    val top = (z?.normY ?: 0.14f) * size.height
                    val w = ((z?.normW ?: 0.90f) * size.width).coerceAtLeast(24f)
                    val h = ((z?.normH ?: 0.24f) * size.height).coerceAtLeast(18f)

                    drawRect(
                        color = AdminBlue.copy(alpha = 0.24f),
                        topLeft = Offset(left, top),
                        size = Size(w, h)
                    )
                    drawRect(
                        color = AdminBlueBright,
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        style = Stroke(width = 3f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                val zoneDesc = settings.scanZone?.let {
                    "X: ${it.x}  Y: ${it.y}  •  ${it.width}×${it.height}  (экран ${it.screenWidth}×${it.screenHeight}, масштаб ${"%.1f".format(it.densityScale)}x)"
                } ?: "Выберите прямоугольную область игрового чата репортов поверх экрана."
                Text(
                    text = zoneDesc,
                    fontFamily = if (settings.scanZone != null) MonoFontFamily else null,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (!Settings.canDrawOverlays(context)) {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            } else {
                                ZoneSelectorOverlayService.start(context)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("launch_zone_selector_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.CropFree, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (settings.scanZone == null) "Выбрать зону" else "Изменить зону")
                    }
                    if (settings.scanZone != null) {
                        OutlinedButton(
                            onClick = { viewModel.resetScanZone() },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, GraphiteBorder)
                        ) {
                            Text("Сбросить", color = TextSecondary)
                        }
                    }
                }
            }
        }

        // Capture Engine Controls
        item {
            TacticalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Авто-сканер", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            text = "Анализирует только выбранную зону",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = settings.scannerEnabled,
                        onCheckedChange = { viewModel.setScannerEnabled(it) },
                        modifier = Modifier.testTag("scanner_master_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (!status.ocrRunning) {
                                viewModel.setScannerEnabled(true)
                                MediaProjectionPermissionActivity.launch(context)
                            } else {
                                ReportScannerService.stop(context)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (status.ocrRunning) StatusRed else AdminBlue
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_ocr_service_btn")
                    ) {
                        Icon(
                            imageVector = if (status.ocrRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (status.ocrRunning) "Стоп OCR" else "Запустить OCR")
                    }
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Accessibility", color = TextPrimary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = StatusAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Игровой движок Grand Mobile может скрывать текст от AccessibilityService. В этом случае используется резервный OCR (MediaProjection + ML Kit). Встроенная офлайн-модель ML Kit оптимизирована под латиницу и цифры — ники и [ID] читаются надёжнее, а кириллический текст может требовать проверки.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                if (status.lastOcrText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Последний распознанный фрагмент:", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = status.lastOcrText,
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminBlueBright
                    )
                }
            }
        }

        // Scan Frequency & Dedup Controls
        item {
            TacticalCard {
                Text(
                    text = "Частота проверки: ${settings.scanIntervalMs} мс",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Slider(
                    value = settings.scanIntervalMs.toFloat(),
                    onValueChange = { viewModel.updateScannerOptions(intervalMs = it.toLong()) },
                    valueRange = 500f..3500f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Защита от повторов", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            text = "Окно дедупликации: ${settings.dedupWindowMs / 1000} сек",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = settings.dedupEnabled,
                        onCheckedChange = { viewModel.updateScannerOptions(dedupEnabled = it) }
                    )
                }

                if (settings.dedupEnabled) {
                    Slider(
                        value = (settings.dedupWindowMs / 1000L).toFloat(),
                        onValueChange = { viewModel.updateScannerOptions(dedupWindowMs = it.toLong() * 1000L) },
                        valueRange = 5f..120f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Отвеченные другим админом",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Показывать репорты, на которые уже ответили",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = settings.showAnsweredReports,
                        onCheckedChange = { viewModel.updateScannerOptions(showAnswered = it) }
                    )
                }
            }
        }

        // Real Line Parser Tester (uses genuine ReportDetector + ReportProcessor)
        item {
            TacticalCard {
                Text("Проверка распознавания строк", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Вставьте строку из чата (формат Nick_Name[ID]: текст), чтобы проверить текущие шаблоны и добавить репорт в очередь обработки.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = testLine,
                    onValueChange = { testLine = it },
                    placeholder = { Text("Viktor_Baran[38]: помогите") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("parser_test_input"),
                    maxLines = 4
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.testParseLine(testLine, enqueueIfMatched = false) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder)
                    ) {
                        Text("Проверить", color = TextPrimary)
                    }
                    Button(
                        onClick = { viewModel.testParseLine(testLine, enqueueIfMatched = true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("parser_enqueue_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("В очередь")
                    }
                }
                if (!parserResult.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = parserResult!!,
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminBlueBright
                    )
                }
            }
        }

        // Editable Regex Patterns Section
        item {
            TacticalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Шаблоны регулярных выражений", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            text = "Кэш активных шаблонов: ${ReportDetector.PATTERN_CACHE.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = { showRegexEditor = !showRegexEditor },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder)
                    ) {
                        Text(if (showRegexEditor) "Скрыть" else "Настроить", color = AdminBlueBright)
                    }
                }

                if (showRegexEditor) {
                    Spacer(modifier = Modifier.height(10.dp))
                    RegexField("REPORT_NODE_PATTERN", patReport) { patReport = it }
                    RegexField("ADM_CHAT_PATTERN", patAdmChat) { patAdmChat = it }
                    RegexField("ADM_PREFIX_PATTERN", patAdmPrefix) { patAdmPrefix = it }
                    RegexField("GAME_LINE_PATTERN", patGameLine) { patGameLine = it }
                    RegexField("STANDALONE_NUMBER_PATTERN", patNumber) { patNumber = it }
                    RegexField("REPORT_COUNT_PATTERN", patCount) { patCount = it }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val def = PatternConfig()
                                patReport = def.reportNodePattern
                                patAdmChat = def.admChatPattern
                                patAdmPrefix = def.admPrefixPattern
                                patGameLine = def.gameLinePattern
                                patNumber = def.standaloneNumberPattern
                                patCount = def.reportCountPattern
                                viewModel.savePatterns(def)
                                Toast.makeText(context, "Шаблоны сброшены", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, GraphiteBorder)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("По умолчанию", color = TextSecondary)
                        }
                        Button(
                            onClick = {
                                val cfg = PatternConfig(
                                    reportNodePattern = patReport,
                                    admChatPattern = patAdmChat,
                                    admPrefixPattern = patAdmPrefix,
                                    gameLinePattern = patGameLine,
                                    standaloneNumberPattern = patNumber,
                                    reportCountPattern = patCount
                                )
                                val allValid = listOf(
                                    patReport, patAdmChat, patAdmPrefix, patGameLine, patNumber, patCount
                                ).all { ReportDetector.isValidRegex(it) }

                                if (allValid) {
                                    viewModel.savePatterns(cfg)
                                    Toast.makeText(context, "Шаблоны сохранены", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Ошибка синтаксиса в одном из regex", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Сохранить")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RegexField(
    label: String,
    value: String,
    onChange: (String) -> Unit
) {
    val valid = remember(value) { ReportDetector.isValidRegex(value) }
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(
            text = if (valid) label else "$label (ошибка синтаксиса)",
            fontFamily = MonoFontFamily,
            style = MaterialTheme.typography.labelSmall,
            color = if (valid) AdminBlueBright else StatusRed
        )
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            isError = !valid,
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
            modifier = Modifier.fillMaxWidth(),
            maxLines = 2
        )
    }
}
