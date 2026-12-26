package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.core.DetectionSource
import com.example.core.ReportData
import com.example.core.ReportStatus

@Entity(tableName = "reports")
data class ReportEntity(
    @PrimaryKey val reportId: String,
    val nickName: String,
    val playerId: Int,
    val messageText: String,
    val rawLine: String,
    val detectedAt: Long,
    val status: String,
    val source: String,
    val answeredByAdmin: String? = null,
    val adminActionsJoined: String = ""
) {
    fun toReportData(): ReportData = ReportData(
        reportId = reportId,
        nickName = nickName,
        playerId = playerId,
        messageText = messageText,
        rawLine = rawLine,
        detectedAt = detectedAt,
        status = runCatching { ReportStatus.valueOf(status) }.getOrDefault(ReportStatus.NEW),
        source = runCatching { DetectionSource.valueOf(source) }.getOrDefault(DetectionSource.ACCESSIBILITY),
        answeredByAdmin = answeredByAdmin,
        adminActions = adminActionsJoined.split("||").filter { it.isNotBlank() }
    )

    companion object {
        fun fromReportData(data: ReportData): ReportEntity = ReportEntity(
            reportId = data.reportId,
            nickName = data.nickName,
            playerId = data.playerId,
            messageText = data.messageText,
            rawLine = data.rawLine,
            detectedAt = data.detectedAt,
            status = data.status.name,
            source = data.source.name,
            answeredByAdmin = data.answeredByAdmin,
            adminActionsJoined = data.adminActions.joinToString("||")
        )
    }
}

@Entity(tableName = "quick_replies")
data class QuickReplyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val text: String,
    val isCommand: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(tableName = "punishment_templates")
data class PunishmentTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val code: String,
    val commandTemplate: String,
    val defaultMinutes: Int,
    val description: String,
    val iconKey: String = "gavel",
    val isQuick: Boolean = true,
    val sortOrder: Int = 0
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val reportId: String? = null,
    val playerNick: String? = null,
    val playerId: Int? = null,
    val actionTitle: String,
    val command: String
)
