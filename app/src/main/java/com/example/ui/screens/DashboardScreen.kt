package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.AdminToolsHub
import com.example.floating_admin_panel.FloatingAdminPanelService
import com.example.report_scanner.MediaProjectionPermissionActivity
import com.example.report_scanner.ReportScannerService
import com.example.report_scanner.ZoneSelectorOverlayService
import com.example.ui.components.ActiveReportCard
import com.example.ui.components.CommandCodePill
import com.example.ui.components.EmptyStateBox
import com.example.ui.components.PermissionRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.TacticalCard
import com.example.ui.theme.AdminBlue
import com.example.ui.theme.AdminBlueBright
import com.example.ui.theme.AdminBlueContainer
import com.example.ui.theme.GraphiteBorder
import com.example.ui.theme.GraphiteCard
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.AdminToolsViewModel

@Composable
fun DashboardScreen(
    viewModel: AdminToolsViewModel,
    onOpenScanner: () -> Unit,
    onOpenPunishments: () -> Unit,
    onOpenQuickReplies: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val status by viewModel.serviceStatus.collectAsStateWithLifecycle()
    val activeReports by viewModel.activeReports.collectAsStateWithLifecycle()
    val targetPlayer by viewModel.targetPlayer.collectAsStateWithLifecycle()
    val pendingCmd by viewModel.pendingCommand.collectAsStateWithLifecycle()

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_dashboard_hero)
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Tactical Hero Banner
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, AdminBlue.copy(alpha = 0.35f)),
                colors = CardDefaults.cardColors(containerColor = GraphiteCard)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 8.2f)
                ) {
                    AsyncImage(
                        model = R.drawable.img_dashboard_hero,
                        contentDescription = "Фон командной панели Admin Tools",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        ObsidianBg.copy(alpha = 0.94f),
                                        ObsidianBg.copy(alpha = 0.72f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = AdminBlueContainer
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = AdminBlueBright,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(18.dp)
                                )
                            }
                            Text(
                                text = "GRAND MOBILE RP",
                                style = MaterialTheme.typography.labelSmall,
                                color = AdminBlueBright
                            )
                        }

                        Column {
                            Text(
                                text = "ADMIN TOOLS",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Сканер, клавиатура и отдельная панель наказаний",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(
                                label = if (settings.scannerEnabled) "Сканер ВКЛ" else "Сканер ВЫКЛ",
                                active = settings.scannerEnabled
                            )
                            StatusBadge(
                                label = if (status.floatingPanelRunning) "Панель ВКЛ" else "Панель ВЫКЛ",
                                active = status.floatingPanelRunning
                            )
                        }
                    }
                }
            }
        }

        // Core Independent System Switches
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TacticalCard(
                    modifier = Modifier.weight(1f),
                    borderColor = if (settings.scannerEnabled) AdminBlue.copy(alpha = 0.6f) else GraphiteBorder
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radar,
                            contentDescription = null,
                            tint = if (settings.scannerEnabled) AdminBlueBright else TextSecondary
                        )
                        Switch(
                            checked = settings.scannerEnabled,
                            onCheckedChange = { enable ->
                                viewModel.setScannerEnabled(enable)
                                if (enable && settings.ocrEnabled && !status.ocrRunning) {
                                    MediaProjectionPermissionActivity.launch(context)
                                } else if (!enable && status.ocrRunning) {
                                    ReportScannerService.stop(context)
                                }
                            },
                            modifier = Modifier.testTag("dashboard_scanner_switch"),
                            colors = SwitchDefaults.colors(checkedTrackColor = AdminBlue)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Сканер", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text(
                        text = if (status.accessibilityConnected) "Accessibility + OCR" else if (status.ocrRunning) "OCR активен" else "Выключен",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                TacticalCard(
                    modifier = Modifier.weight(1f),
                    borderColor = if (status.floatingPanelRunning) StatusGreen.copy(alpha = 0.55f) else GraphiteBorder
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = if (status.floatingPanelRunning) StatusGreen else TextSecondary
                        )
                        Switch(
                            checked = status.floatingPanelRunning,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    if (!Settings.canDrawOverlays(context)) {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                        )
                                    } else {
                                        val started = FloatingAdminPanelService.start(context)
                                        viewModel.updatePanelOptions(enabled = started)
                                    }
                                } else {
                                    FloatingAdminPanelService.stop(context)
                                    viewModel.updatePanelOptions(enabled = false)
                                }
                            },
                            modifier = Modifier.testTag("dashboard_panel_switch"),
                            colors = SwitchDefaults.colors(checkedTrackColor = StatusGreen)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Плавающая панель", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text(
                        text = "Поверх игры без IME",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Quick Actions Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                        .testTag("select_zone_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp)
                ) {
                    Icon(Icons.Rounded.CropFree, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Выбрать зону", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenPunishments,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_punishments_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GraphiteBorder),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp)
                ) {
                    Icon(Icons.Rounded.Gavel, contentDescription = null, tint = StatusRed, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Наказания", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
                }
            }
        }

        // Active pending command banner if any
        pendingCmd?.let { cmd ->
            item {
                TacticalCard(borderColor = AdminBlue) {
                    Text(
                        text = "Подготовленная команда (${cmd.type.labelRu})",
                        style = MaterialTheme.typography.labelMedium,
                        color = AdminBlueBright
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    CommandCodePill(cmd.command)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { AdminToolsHub.commandManager.copyCommandToClipboard(context, cmd.command, true) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Скопировать")
                        }
                        OutlinedButton(
                            onClick = { AdminToolsHub.commandManager.clearPending() },
                            modifier = Modifier.weight(0.7f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, GraphiteBorder)
                        ) {
                            Text("Скрыть", color = TextSecondary)
                        }
                    }
                }
            }
        }

        // Selected Target Player card
        item {
            TacticalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(AdminBlueContainer, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = AdminBlueBright)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Текущая цель", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                        Text(
                            text = targetPlayer?.let { "${it.nickName} [${it.playerId}]" } ?: "Игрок не выбран",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        if (targetPlayer?.messagePreview != null) {
                            Text(
                                text = targetPlayer!!.messagePreview!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenPunishments,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder)
                    ) {
                        Text("Наказать", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }
                }
            }
        }

        // System Readiness & Permissions
        item {
            SectionHeader(title = "Системные разрешения", subtitle = "Проверьте статусы перед запуском игры")
            TacticalCard {
                PermissionRow(
                    title = "Поверх других приложений",
                    subtitle = "Нужно для плавающей панели и выбора зоны",
                    granted = status.overlayPermissionGranted,
                    actionLabel = "Разрешить",
                    testTag = "perm_overlay_btn",
                    onAction = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }
                )
                PermissionRow(
                    title = "Accessibility Service",
                    subtitle = "Основное чтение текста внутри выбранной зоны",
                    granted = status.accessibilityConnected,
                    actionLabel = "Открыть",
                    testTag = "perm_accessibility_btn",
                    onAction = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                )
                PermissionRow(
                    title = "Admin Keyboard (IME)",
                    subtitle = if (status.keyboardSelected) "Выбрана основной клавиатурой" else "Включите и выберите для быстрых ответов",
                    granted = status.keyboardEnabled && status.keyboardSelected,
                    actionLabel = if (!status.keyboardEnabled) "Включить" else "Выбрать",
                    testTag = "perm_keyboard_btn",
                    onAction = {
                        if (!status.keyboardEnabled) {
                            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                        } else {
                            val imm = context.getSystemService(InputMethodManager::class.java)
                            imm?.showInputMethodPicker()
                        }
                    }
                )
            }
        }

        // Last error banner if any
        status.lastError?.let { err ->
            item {
                TacticalCard(borderColor = StatusAmber.copy(alpha = 0.5f)) {
                    Text("Уведомление сервиса", style = MaterialTheme.typography.labelMedium, color = StatusAmber)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                }
            }
        }

        // Active Reports Queue
        item {
            SectionHeader(
                title = "Активные репорты (${activeReports.size})",
                subtitle = "Отсортированы по времени обнаружения",
                trailing = {
                    OutlinedButton(
                        onClick = onOpenScanner,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GraphiteBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Сканер", style = MaterialTheme.typography.labelMedium, color = AdminBlueBright)
                    }
                }
            )
        }

        if (activeReports.isEmpty()) {
            item {
                EmptyStateBox(
                    icon = Icons.Rounded.Radar,
                    title = "Новых репортов пока нет",
                    description = "Настройте зону сканирования, включите сканер и запустите Grand Mobile. Обнаруженные обращения появятся здесь и в Admin Keyboard.",
                    actionLabel = "Перейти к сканеру",
                    onAction = onOpenScanner
                )
            }
        } else {
            items(activeReports, key = { it.reportId }) { report ->
                ActiveReportCard(
                    report = report,
                    onFollow = { viewModel.followReport(context, report) },
                    onAnswer = {
                        val defaultReply = settings.activeFollowAnswerTemplate
                        viewModel.prepareAnswerForReport(context, report, defaultReply)
                        onOpenQuickReplies()
                    },
                    onPunish = {
                        AdminToolsHub.selectTargetFromReport(report)
                        onOpenPunishments()
                    },
                    onSkip = { viewModel.dismissReport(report.reportId) }
                )
            }
        }

        // Footer quick note about keyboard
        item {
            TacticalCard(containerColor = ObsidianBg) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Keyboard, contentDescription = null, tint = AdminBlueBright, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Плавающая панель ADMIN работает независимо от клавиатуры и остаётся поверх игры даже при закрытом чате.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
