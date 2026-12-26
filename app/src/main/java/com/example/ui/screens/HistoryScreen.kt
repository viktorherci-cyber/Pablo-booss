package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ReportStatus
import com.example.ui.components.CommandCodePill
import com.example.ui.components.EmptyStateBox
import com.example.ui.components.ReportStatusChip
import com.example.ui.components.SectionHeader
import com.example.ui.components.TacticalCard
import com.example.ui.components.formatDateTime
import com.example.ui.theme.AdminBlueBright
import com.example.ui.theme.GraphiteBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusRed
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.AdminToolsViewModel

@Composable
fun HistoryScreen(viewModel: AdminToolsViewModel) {
    val reports by viewModel.historyReports.collectAsStateWithLifecycle()
    val logs by viewModel.actionLogs.collectAsStateWithLifecycle()

    var tabIndex by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<ReportStatus?>(null) }

    val filteredReports = remember(reports, search, statusFilter) {
        reports.filter { r ->
            val matchStatus = statusFilter == null || r.status == statusFilter
            val q = search.trim().lowercase()
            val matchQuery = q.isBlank() ||
                r.nickName.lowercase().contains(q) ||
                r.playerId.toString().contains(q) ||
                r.messageText.lowercase().contains(q)
            matchStatus && matchQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex, containerColor = ObsidianBg) {
            Tab(
                selected = tabIndex == 0,
                onClick = { tabIndex = 0 },
                text = { Text("Репорты (${reports.size})") }
            )
            Tab(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                text = { Text("Действия (${logs.size})") }
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (tabIndex == 0) {
                item {
                    SectionHeader(
                        title = "История обращений",
                        subtitle = "Локальное хранилище Room Database",
                        trailing = {
                            if (reports.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { viewModel.clearReportsHistory() },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, GraphiteBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("Очистить", style = MaterialTheme.typography.labelMedium, color = StatusRed)
                                }
                            }
                        }
                    )
                }

                item {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Поиск по нику, ID или тексту") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = statusFilter == null,
                                onClick = { statusFilter = null },
                                label = { Text("Все") }
                            )
                        }
                        items(ReportStatus.entries) { st ->
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = if (statusFilter == st) null else st },
                                label = { Text(st.labelRu) }
                            )
                        }
                    }
                }

                if (filteredReports.isEmpty()) {
                    item {
                        EmptyStateBox(
                            icon = Icons.Rounded.History,
                            title = "История пуста",
                            description = "Все обнаруженные сканером репорты и ваши действия сохраняются локально на устройстве."
                        )
                    }
                } else {
                    items(filteredReports, key = { it.reportId }) { report ->
                        TacticalCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${report.nickName} [${report.playerId}]",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${formatDateTime(report.detectedAt)} • ${report.source.labelRu}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                                ReportStatusChip(report.status)
                                IconButton(onClick = { viewModel.deleteHistoryReport(report.reportId) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить", tint = TextMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(report.messageText, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            if (report.adminActions.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                report.adminActions.forEach { act ->
                                    Text(
                                        text = "→ $act",
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AdminBlueBright
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    SectionHeader(
                        title = "Журнал команд",
                        subtitle = "Выполненные и скопированные команды администратора",
                        trailing = {
                            if (logs.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { viewModel.clearActionLogs() },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, GraphiteBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("Очистить", style = MaterialTheme.typography.labelMedium, color = StatusRed)
                                }
                            }
                        }
                    )
                }

                if (logs.isEmpty()) {
                    item {
                        EmptyStateBox(
                            icon = Icons.Rounded.Terminal,
                            title = "Журнал пуст",
                            description = "Подтверждённые команды /ans, /sp и /jail будут фиксироваться здесь."
                        )
                    }
                } else {
                    items(logs, key = { it.id }) { log ->
                        TacticalCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(log.actionTitle, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(formatDateTime(log.timestamp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                            if (!log.playerNick.isNullOrBlank() || log.playerId != null) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${log.playerNick ?: "Игрок"} [${log.playerId ?: "—"}]",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            CommandCodePill(log.command)
                        }
                    }
                }
            }
        }
    }
}
