package com.example

import com.example.core.AdminSettings
import com.example.core.DetectionSource
import com.example.core.PatternConfig
import com.example.core.ReportStatus
import com.example.core.TargetPlayer
import com.example.database.PunishmentTemplateEntity
import com.example.punishment_system.PunishmentManager
import com.example.report_detection.ReportDetector
import com.example.report_processing.ReportProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportPipelineUnitTest {

    @Test
    fun parsesValidPlayerReportAndExtractsId() {
        val raw = "  Viktor_Baran[38]:  помогите пожалуйста  "
        val report = ReportDetector.parseLine(
            rawLine = raw,
            config = PatternConfig(),
            source = DetectionSource.ACCESSIBILITY,
            showAnsweredReports = false,
            nowMs = 1000L
        )
        assertNotNull(report)
        assertEquals("Viktor_Baran", report!!.nickName)
        assertEquals(38, report.playerId)
        assertEquals("помогите пожалуйста", report.messageText)
        assertEquals(ReportStatus.NEW, report.status)
        assertEquals(38, ReportDetector.extractHelpPlayerId(raw))
    }

    @Test
    fun cleansColorTagsAndWhitespace() {
        val cleaned = ReportDetector.cleanReportText("{FFFFFF}Viktor_Baran[38]:\t  помогите\n")
        assertEquals("Viktor_Baran[38]: помогите", cleaned)
    }

    @Test
    fun rejectsArbitraryBracketNumbers() {
        assertNull(ReportDetector.parseLine("Онлайн сервера [542]", PatternConfig(), DetectionSource.OCR, false))
        assertNull(ReportDetector.parseLine("[38]", PatternConfig(), DetectionSource.OCR, false))
        assertNull(ReportDetector.parseLine("12345[67]: test", PatternConfig(), DetectionSource.OCR, false))
        assertNull(ReportDetector.parseLine("GPS[12]: метка установлена", PatternConfig(), DetectionSource.OCR, false))
    }

    @Test
    fun handlesAdminAnswerVisibilityToggle() {
        val line = "Admin_Name[12] ответил Viktor_Baran[38]: слежу за вами"
        val hidden = ReportDetector.parseLine(line, PatternConfig(), DetectionSource.ACCESSIBILITY, showAnsweredReports = false)
        assertNull(hidden)

        val shown = ReportDetector.parseLine(line, PatternConfig(), DetectionSource.ACCESSIBILITY, showAnsweredReports = true)
        assertNotNull(shown)
        assertEquals("Viktor_Baran", shown!!.nickName)
        assertEquals(38, shown.playerId)
        assertEquals(ReportStatus.ANSWERED, shown.status)
    }

    @Test
    fun deduplicatesRepeatedReportButAcceptsNewMessageFromSamePlayer() {
        val processor = ReportProcessor()
        val settings = AdminSettings(dedupEnabled = true, dedupWindowMs = 30_000L)

        val first = processor.checkReports(listOf("Viktor_Baran[38]: помогите"), settings, DetectionSource.OCR, nowMs = 1_000L)
        assertEquals(1, first.size)

        // Same report still on screen inside dedup window
        val repeat = processor.checkReports(listOf("Viktor_Baran[38]: помогите"), settings, DetectionSource.OCR, forceProcess = true, nowMs = 5_000L)
        assertTrue(repeat.isEmpty())

        // Same player sends a different message -> must be treated as NEW
        val second = processor.checkReports(listOf("Viktor_Baran[38]: застрял в текстуре"), settings, DetectionSource.OCR, nowMs = 8_000L)
        assertEquals(1, second.size)
        assertEquals("застрял в текстуре", second.first().messageText)
    }

    @Test
    fun buildsPunishmentCommandPreviewCorrectly() {
        val tpl = PunishmentTemplateEntity(
            name = "Deathmatch",
            code = "DM",
            commandTemplate = "/jail {ID} {TIME} DM",
            defaultMinutes = 40,
            description = "DM"
        )
        val target = TargetPlayer(nickName = "Viktor_Baran", playerId = 38)
        val preview = PunishmentManager.buildPreview(target, tpl, 40)
        assertEquals("/jail 38 40 DM", preview.command)
    }
}
