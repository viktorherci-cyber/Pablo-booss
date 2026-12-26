package com.example.punishment_system

import com.example.core.CommandType
import com.example.core.PendingCommand
import com.example.core.TargetPlayer
import com.example.database.PunishmentTemplateEntity

data class PunishmentPreview(
    val playerNick: String,
    val playerId: Int,
    val template: PunishmentTemplateEntity,
    val durationMinutes: Int,
    val command: String
)

object PunishmentManager {

    val PRESET_DURATIONS = listOf(10, 15, 20, 30, 40, 60, 90, 120)

    fun formatCommand(
        template: PunishmentTemplateEntity,
        playerId: Int,
        durationMinutes: Int
    ): String {
        return template.commandTemplate
            .replace("{ID}", playerId.toString(), ignoreCase = true)
            .replace("{TIME}", durationMinutes.toString(), ignoreCase = true)
            .trim()
    }

    fun buildPreview(
        target: TargetPlayer,
        template: PunishmentTemplateEntity,
        durationMinutes: Int = template.defaultMinutes
    ): PunishmentPreview {
        val safeTime = durationMinutes.coerceIn(1, 9999)
        return PunishmentPreview(
            playerNick = target.nickName.ifBlank { "Игрок" },
            playerId = target.playerId,
            template = template,
            durationMinutes = safeTime,
            command = formatCommand(template, target.playerId, safeTime)
        )
    }

    fun toPendingCommand(preview: PunishmentPreview, reportId: String? = null): PendingCommand {
        return PendingCommand(
            type = CommandType.PUNISHMENT,
            command = preview.command,
            playerNick = preview.playerNick,
            playerId = preview.playerId,
            reportId = reportId,
            violationCode = preview.template.code,
            durationMinutes = preview.durationMinutes,
            description = "${preview.template.name} (${preview.template.code}) • ${preview.durationMinutes} мин"
        )
    }
}
