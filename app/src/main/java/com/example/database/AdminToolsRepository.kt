package com.example.database

import com.example.core.ReportData
import com.example.core.ReportStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AdminToolsRepository(private val db: AdminToolsDatabase) {

    val reportsHistory: Flow<List<ReportData>> =
        db.reportDao().observeAll().map { list -> list.map { it.toReportData() } }

    val quickReplies: Flow<List<QuickReplyEntity>> = db.quickReplyDao().observeAll()

    val punishments: Flow<List<PunishmentTemplateEntity>> = db.punishmentDao().observeAll()

    val actionLogs: Flow<List<ActionLogEntity>> = db.actionLogDao().observeRecent()

    suspend fun ensureDefaultsSeeded() {
        if (db.quickReplyDao().count() == 0) {
            db.quickReplyDao().insertAll(defaultQuickReplies())
        }
        if (db.punishmentDao().count() == 0) {
            db.punishmentDao().insertAll(defaultPunishments())
        }
    }

    suspend fun upsertReport(report: ReportData) {
        val existing = db.reportDao().getById(report.reportId)
        val merged = if (existing != null) {
            val actions = (existing.adminActionsJoined.split("||").filter { it.isNotBlank() } + report.adminActions).distinct()
            report.copy(
                adminActions = actions,
                detectedAt = minOf(existing.detectedAt, report.detectedAt)
            )
        } else {
            report
        }
        db.reportDao().upsert(ReportEntity.fromReportData(merged))
    }

    suspend fun updateReportStatus(reportId: String, status: ReportStatus, actionNote: String? = null) {
        val existing = db.reportDao().getById(reportId)
        if (existing != null) {
            val actions = existing.adminActionsJoined
                .split("||")
                .filter { it.isNotBlank() }
                .toMutableList()
            if (!actionNote.isNullOrBlank() && actionNote !in actions) {
                actions.add(actionNote)
            }
            db.reportDao().upsert(
                existing.copy(
                    status = status.name,
                    adminActionsJoined = actions.joinToString("||")
                )
            )
        } else {
            db.reportDao().updateStatus(reportId, status.name)
        }
    }

    suspend fun deleteReport(reportId: String) = db.reportDao().deleteById(reportId)

    suspend fun clearReportsHistory() = db.reportDao().clearAll()

    suspend fun saveQuickReply(item: QuickReplyEntity) {
        if (item.id == 0L) db.quickReplyDao().insert(item)
        else db.quickReplyDao().update(item)
    }

    suspend fun deleteQuickReply(item: QuickReplyEntity) = db.quickReplyDao().delete(item)

    suspend fun savePunishment(item: PunishmentTemplateEntity) {
        if (item.id == 0L) db.punishmentDao().insert(item)
        else db.punishmentDao().update(item)
    }

    suspend fun deletePunishment(item: PunishmentTemplateEntity) = db.punishmentDao().delete(item)

    suspend fun logAction(
        reportId: String?,
        playerNick: String?,
        playerId: Int?,
        title: String,
        command: String
    ) {
        db.actionLogDao().insert(
            ActionLogEntity(
                timestamp = System.currentTimeMillis(),
                reportId = reportId,
                playerNick = playerNick,
                playerId = playerId,
                actionTitle = title,
                command = command
            )
        )
    }

    suspend fun clearActionLogs() = db.actionLogDao().clearAll()

    companion object {
        fun defaultQuickReplies(): List<QuickReplyEntity> = listOf(
            QuickReplyEntity(
                title = "Работаем",
                text = "Доброго времени, администрация работает по вашему обращению.",
                isCommand = false,
                sortOrder = 0
            ),
            QuickReplyEntity(
                title = "Ожидайте",
                text = "Ожидайте, пожалуйста.",
                isCommand = false,
                sortOrder = 1
            ),
            QuickReplyEntity(
                title = "Уточните",
                text = "Уточните подробнее вашу проблему.",
                isCommand = false,
                sortOrder = 2
            ),
            QuickReplyEntity(
                title = "Принято",
                text = "Ваше обращение принято.",
                isCommand = false,
                sortOrder = 3
            ),
            QuickReplyEntity(
                title = "Спасибо",
                text = "Спасибо за обращение.",
                isCommand = false,
                sortOrder = 4
            ),
            QuickReplyEntity(
                title = "Слежка (/sp)",
                text = "/sp {ID}",
                isCommand = true,
                sortOrder = 5
            ),
            QuickReplyEntity(
                title = "Отчет (/ans)",
                text = "/ans {ID} Приятной игры на Grand Mobile!",
                isCommand = true,
                sortOrder = 6
            )
        )

        fun defaultPunishments(): List<PunishmentTemplateEntity> = listOf(
            PunishmentTemplateEntity(
                name = "Deathmatch",
                code = "DM",
                commandTemplate = "/jail {ID} {TIME} DM",
                defaultMinutes = 40,
                description = "Убийство или нанесение урона без RP-причины",
                iconKey = "flash",
                isQuick = true,
                sortOrder = 0
            ),
            PunishmentTemplateEntity(
                name = "DriveBy",
                code = "DB",
                commandTemplate = "/jail {ID} {TIME} DB",
                defaultMinutes = 30,
                description = "Убийство или наезд транспортом без причины",
                iconKey = "car",
                isQuick = true,
                sortOrder = 1
            ),
            PunishmentTemplateEntity(
                name = "TeamKill",
                code = "TK",
                commandTemplate = "/jail {ID} {TIME} TK",
                defaultMinutes = 40,
                description = "Нанесение урона членам своей фракции",
                iconKey = "groups",
                isQuick = true,
                sortOrder = 2
            ),
            PunishmentTemplateEntity(
                name = "MetaGaming",
                code = "MG",
                commandTemplate = "/mute {ID} {TIME} MG",
                defaultMinutes = 30,
                description = "Использование OOC-информации в IC-чате",
                iconKey = "chat",
                isQuick = true,
                sortOrder = 3
            ),
            PunishmentTemplateEntity(
                name = "PowerGaming",
                code = "PG",
                commandTemplate = "/jail {ID} {TIME} PG",
                defaultMinutes = 30,
                description = "Преувеличение физических возможностей персонажа",
                iconKey = "shield",
                isQuick = true,
                sortOrder = 4
            ),
            PunishmentTemplateEntity(
                name = "SpawnKill",
                code = "SK",
                commandTemplate = "/jail {ID} {TIME} SK",
                defaultMinutes = 60,
                description = "Убийство игрока на месте появления",
                iconKey = "warning",
                isQuick = false,
                sortOrder = 5
            ),
            PunishmentTemplateEntity(
                name = "NonRP поведение",
                code = "NRP",
                commandTemplate = "/jail {ID} {TIME} NonRP",
                defaultMinutes = 30,
                description = "Действия, нарушающие логику ролевой игры",
                iconKey = "gavel",
                isQuick = false,
                sortOrder = 6
            )
        )
    }
}
