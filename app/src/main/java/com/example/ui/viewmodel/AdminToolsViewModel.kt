package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AdminSettings
import com.example.core.AdminToolsHub
import com.example.core.DetectionSource
import com.example.core.KeyboardThemeMode
import com.example.core.PatternConfig
import com.example.core.PendingCommand
import com.example.core.ReportData
import com.example.core.ReportStatus
import com.example.core.ScanZone
import com.example.core.ServiceStatus
import com.example.core.TargetPlayer
import com.example.database.ActionLogEntity
import com.example.database.PunishmentTemplateEntity
import com.example.database.QuickReplyEntity
import com.example.punishment_system.PunishmentManager
import com.example.report_detection.ReportDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AdminToolsViewModel : ViewModel() {

    val settings: StateFlow<AdminSettings> = AdminToolsHub.settings
    val serviceStatus: StateFlow<ServiceStatus> = AdminToolsHub.serviceStatus
    val activeReports: StateFlow<List<ReportData>> = AdminToolsHub.activeReports
    val historyReports: StateFlow<List<ReportData>> = AdminToolsHub.historyReports
    val quickReplies: StateFlow<List<QuickReplyEntity>> = AdminToolsHub.quickReplies
    val punishments: StateFlow<List<PunishmentTemplateEntity>> = AdminToolsHub.punishments
    val actionLogs: StateFlow<List<ActionLogEntity>> = AdminToolsHub.actionLogs
    val targetPlayer: StateFlow<TargetPlayer?> = AdminToolsHub.targetPlayer
    val pendingCommand: StateFlow<PendingCommand?> = AdminToolsHub.commandManager.pendingCommand
    val followUpCommand: StateFlow<PendingCommand?> = AdminToolsHub.commandManager.followUpSpCommand

    private val _parserTestResult = MutableStateFlow<String?>(null)
    val parserTestResult: StateFlow<String?> = _parserTestResult.asStateFlow()

    fun refreshPermissions() {
        AdminToolsHub.refreshSystemPermissions()
    }

    fun setScannerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            AdminToolsHub.settingsStore.updateScannerSettings(enabled = enabled)
        }
    }

    fun updateScannerOptions(
        ocrEnabled: Boolean? = null,
        intervalMs: Long? = null,
        dedupEnabled: Boolean? = null,
        dedupWindowMs: Long? = null,
        showAnswered: Boolean? = null
    ) {
        viewModelScope.launch {
            AdminToolsHub.settingsStore.updateScannerSettings(
                ocrEnabled = ocrEnabled,
                intervalMs = intervalMs,
                dedupEnabled = dedupEnabled,
                dedupWindowMs = dedupWindowMs,
                showAnswered = showAnswered
            )
        }
    }

    fun saveScanZone(zone: ScanZone) {
        viewModelScope.launch {
            AdminToolsHub.settingsStore.saveScanZone(zone)
        }
    }

    fun resetScanZone() {
        viewModelScope.launch {
            AdminToolsHub.settingsStore.resetScanZone()
        }
    }

    fun savePatterns(patterns: PatternConfig) {
        viewModelScope.launch {
            ReportDetector.PATTERN_CACHE.clear()
            AdminToolsHub.settingsStore.savePatterns(patterns)
        }
    }

    fun updateKeyboardOptions(
        theme: KeyboardThemeMode? = null,
        heightDp: Int? = null,
        showReports: Boolean? = null,
        showReplies: Boolean? = null,
        followTemplate: String? = null
    ) {
        viewModelScope.launch {
            AdminToolsHub.settingsStore.updateKeyboardSettings(
                theme = theme,
                heightDp = heightDp,
                showReports = showReports,
                showReplies = showReplies,
                followTemplate = followTemplate
            )
        }
    }

    fun updatePanelOptions(
        enabled: Boolean? = null,
        sizePercent: Int? = null,
        alphaPercent: Int? = null,
        compactMode: Boolean? = null,
        showPunish: Boolean? = null,
        showQuick: Boolean? = null,
        showPlayer: Boolean? = null,
        showSettings: Boolean? = null
    ) {
        viewModelScope.launch {
            AdminToolsHub.settingsStore.updatePanelSettings(
                enabled = enabled,
                sizePercent = sizePercent,
                alphaPercent = alphaPercent,
                compactMode = compactMode,
                showPunish = showPunish,
                showQuick = showQuick,
                showPlayer = showPlayer,
                showSettings = showSettings
            )
        }
    }

    fun saveQuickReply(item: QuickReplyEntity) {
        viewModelScope.launch {
            AdminToolsHub.repository.saveQuickReply(item)
        }
    }

    fun deleteQuickReply(item: QuickReplyEntity) {
        viewModelScope.launch {
            AdminToolsHub.repository.deleteQuickReply(item)
        }
    }

    fun savePunishment(item: PunishmentTemplateEntity) {
        viewModelScope.launch {
            AdminToolsHub.repository.savePunishment(item)
        }
    }

    fun deletePunishment(item: PunishmentTemplateEntity) {
        viewModelScope.launch {
            AdminToolsHub.repository.deletePunishment(item)
        }
    }

    fun setManualPlayer(id: Int, nick: String = "") {
        AdminToolsHub.setManualTargetPlayer(id, nick)
    }

    fun followReport(context: Context, report: ReportData) {
        AdminToolsHub.selectTargetFromReport(report)
        val pending = AdminToolsHub.commandManager.queueFollowFlow(
            report = report,
            answerTemplate = settings.value.activeFollowAnswerTemplate
        )
        AdminToolsHub.markReportStatus(report.reportId, ReportStatus.FOLLOWING, "Выбрано: Следить")
        AdminToolsHub.commandManager.copyCommandToClipboard(context, pending.command, showToast = true)
    }

    fun prepareAnswerForReport(context: Context, report: ReportData, replyText: String) {
        AdminToolsHub.selectTargetFromReport(report)
        val cmd = AdminToolsHub.commandManager.buildAnswerCommand(report.playerId, replyText)
        AdminToolsHub.commandManager.queueCustomOrQuickCommand(
            rawCommand = cmd,
            playerNick = report.nickName,
            playerId = report.playerId,
            reportId = report.reportId,
            description = "Ответ на репорт"
        )
        AdminToolsHub.commandManager.copyCommandToClipboard(context, cmd, showToast = true)
        AdminToolsHub.recordAdminAction(
            reportId = report.reportId,
            playerNick = report.nickName,
            playerId = report.playerId,
            title = "Ответ (/ans)",
            command = cmd
        )
    }

    fun confirmPunishment(context: Context, template: PunishmentTemplateEntity, duration: Int) {
        val target = targetPlayer.value ?: return
        val preview = PunishmentManager.buildPreview(target, template, duration)
        val pending = PunishmentManager.toPendingCommand(preview, target.reportId)
        AdminToolsHub.commandManager.queuePunishmentCommand(pending)
        AdminToolsHub.commandManager.copyCommandToClipboard(context, preview.command, showToast = true)
        AdminToolsHub.recordAdminAction(
            reportId = target.reportId,
            playerNick = preview.playerNick,
            playerId = preview.playerId,
            title = "Наказание ${template.code}",
            command = preview.command
        )
        target.reportId?.let { rid ->
            AdminToolsHub.markReportStatus(rid, ReportStatus.CLOSED, preview.command)
        }
    }

    fun dismissReport(reportId: String) {
        AdminToolsHub.dismissReport(reportId)
    }

    fun deleteHistoryReport(reportId: String) {
        viewModelScope.launch {
            AdminToolsHub.repository.deleteReport(reportId)
        }
    }

    fun clearReportsHistory() {
        viewModelScope.launch {
            AdminToolsHub.repository.clearReportsHistory()
            AdminToolsHub.reportProcessor.clearActiveQueue()
            AdminToolsHub.reportProcessor.resetDedupCache()
        }
    }

    fun clearActionLogs() {
        viewModelScope.launch {
            AdminToolsHub.repository.clearActionLogs()
        }
    }

    fun testParseLine(rawInput: String, enqueueIfMatched: Boolean) {
        val lines = rawInput.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            _parserTestResult.value = "Введите строку для проверки формата"
            return
        }
        val current = settings.value
        val results = lines.mapNotNull { line ->
            ReportDetector.parseLine(
                rawLine = line,
                config = current.patterns,
                source = DetectionSource.MANUAL_CHECK,
                showAnsweredReports = current.showAnsweredReports
            )
        }

        if (results.isEmpty()) {
            val count = ReportDetector.extractReportCount(rawInput, current.patterns)
            _parserTestResult.value = if (count != null) {
                "Обнаружен счётчик обращений: $count (не является репортом игрока)"
            } else {
                "Формат не распознан как репорт. Проверьте структуру Nick_Name[ID]: текст"
            }
        } else {
            val summary = results.joinToString("\n") {
                "• ${it.nickName} [${it.playerId}] (${it.status.labelRu}): ${it.messageText}"
            }
            if (enqueueIfMatched) {
                val added = AdminToolsHub.processIncomingLines(lines, DetectionSource.MANUAL_CHECK, forceProcess = true)
                _parserTestResult.value = "Распознано: ${results.size}, добавлено в очередь: ${added.size}\n$summary"
            } else {
                _parserTestResult.value = "Распознано: ${results.size}\n$summary"
            }
        }
    }

    fun clearParserTestResult() {
        _parserTestResult.value = null
    }
}
