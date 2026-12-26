package com.example.command_manager

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import com.example.core.CommandType
import com.example.core.PendingCommand
import com.example.core.ReportData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates safe command creation, two-step /ans -> /sp follow-up queue,
 * clipboard fallback, and confirmation-gated insertion into the game chat.
 */
class CommandManager {

    private val _pendingCommand = MutableStateFlow<PendingCommand?>(null)
    val pendingCommand: StateFlow<PendingCommand?> = _pendingCommand.asStateFlow()

    private val _followUpSpCommand = MutableStateFlow<PendingCommand?>(null)
    val followUpSpCommand: StateFlow<PendingCommand?> = _followUpSpCommand.asStateFlow()

    private val _lastFeedback = MutableStateFlow<String?>(null)
    val lastFeedback: StateFlow<String?> = _lastFeedback.asStateFlow()

    fun buildAnswerCommand(playerId: Int, text: String): String {
        val cleanText = text.trim()
        return "/ans $playerId $cleanText"
    }

    fun buildSpectateCommand(playerId: Int): String = "/sp $playerId"

    fun queueFollowFlow(report: ReportData, answerTemplate: String): PendingCommand {
        val ansCommand = buildAnswerCommand(report.playerId, answerTemplate)
        val spCommand = buildSpectateCommand(report.playerId)
        val pending = PendingCommand(
            type = CommandType.ANSWER,
            command = ansCommand,
            playerNick = report.nickName,
            playerId = report.playerId,
            reportId = report.reportId,
            followUpCommand = spCommand,
            description = "Ответ игроку ${report.nickName} [${report.playerId}] перед слежкой"
        )
        _pendingCommand.value = pending
        // Prepare /sp follow-up to be offered once chat re-opens
        _followUpSpCommand.value = PendingCommand(
            type = CommandType.SPECTATE,
            command = spCommand,
            playerNick = report.nickName,
            playerId = report.playerId,
            reportId = report.reportId,
            description = "Перейти в наблюдение за ${report.nickName} [${report.playerId}]"
        )
        return pending
    }

    fun queueCustomOrQuickCommand(
        rawCommand: String,
        playerNick: String?,
        playerId: Int?,
        reportId: String?,
        type: CommandType = CommandType.CUSTOM,
        description: String = ""
    ): PendingCommand {
        val resolved = resolvePlaceholders(rawCommand, playerId, null)
        val cmd = PendingCommand(
            type = type,
            command = resolved,
            playerNick = playerNick,
            playerId = playerId,
            reportId = reportId,
            description = description
        )
        _pendingCommand.value = cmd
        return cmd
    }

    fun queuePunishmentCommand(pending: PendingCommand) {
        _pendingCommand.value = pending
    }

    fun promoteFollowUpToPending(): PendingCommand? {
        val follow = _followUpSpCommand.value ?: return null
        _pendingCommand.value = follow
        _followUpSpCommand.value = null
        return follow
    }

    fun clearPending() {
        _pendingCommand.value = null
    }

    fun clearFollowUp() {
        _followUpSpCommand.value = null
    }

    fun resolvePlaceholders(template: String, playerId: Int?, timeMinutes: Int?): String {
        var result = template.trim()
        if (playerId != null) {
            result = result.replace("{ID}", playerId.toString(), ignoreCase = true)
        }
        if (timeMinutes != null) {
            result = result.replace("{TIME}", timeMinutes.toString(), ignoreCase = true)
        }
        return result
    }

    /**
     * Copies a command safely to clipboard with clear user notification.
     * Used when game chat InputConnection isn't currently active.
     */
    fun copyCommandToClipboard(context: Context, command: String, showToast: Boolean = true) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Admin Command", command))
        _lastFeedback.value = "Скопировано: $command"
        if (showToast) {
            Toast.makeText(
                context,
                "Команда скопирована — откройте игровой чат и вставьте: $command",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun setFeedback(message: String?) {
        _lastFeedback.value = message
    }
}
