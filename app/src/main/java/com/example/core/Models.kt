package com.example.core

import android.graphics.Rect

enum class ReportStatus(val labelRu: String) {
    NEW("Новый"),
    DETECTED("Обнаружен"),
    ANSWERED("Отвечен"),
    FOLLOWING("Слежка"),
    CLOSED("Закрыт")
}

enum class DetectionSource(val labelRu: String) {
    ACCESSIBILITY("Accessibility"),
    OCR("ML Kit OCR"),
    MANUAL_CHECK("Проверка")
}

/**
 * Single unified ReportData object shared between Scanner, Detection,
 * Processing, Admin Keyboard, Floating Admin Panel, and UI screens.
 */
data class ReportData(
    val reportId: String,
    val nickName: String,
    val playerId: Int,
    val messageText: String,
    val rawLine: String,
    val detectedAt: Long = System.currentTimeMillis(),
    val status: ReportStatus = ReportStatus.NEW,
    val source: DetectionSource = DetectionSource.ACCESSIBILITY,
    val answeredByAdmin: String? = null,
    val adminActions: List<String> = emptyList(),
    val bounds: Rect? = null
) {
    val displayHeader: String
        get() = "$nickName [$playerId]"
}

data class TextNodeSnapshot(
    val text: String,
    val bounds: Rect
)

/**
 * Stores both absolute coordinates and normalized ratios along with
 * reference screen dimensions and density scale so the scan zone restores
 * accurately across resolution or orientation changes.
 */
data class ScanZone(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val screenWidth: Int,
    val screenHeight: Int,
    val densityScale: Float,
    val isConfigured: Boolean = true
) {
    val normX: Float get() = if (screenWidth > 0) x.toFloat() / screenWidth else 0.04f
    val normY: Float get() = if (screenHeight > 0) y.toFloat() / screenHeight else 0.08f
    val normW: Float get() = if (screenWidth > 0) width.toFloat() / screenWidth else 0.52f
    val normH: Float get() = if (screenHeight > 0) height.toFloat() / screenHeight else 0.30f

    fun toRectForScreen(targetWidth: Int, targetHeight: Int): Rect {
        if (targetWidth <= 0 || targetHeight <= 0) {
            return Rect(x, y, x + width, y + height)
        }
        if (targetWidth == screenWidth && targetHeight == screenHeight) {
            return Rect(
                x.coerceIn(0, targetWidth),
                y.coerceIn(0, targetHeight),
                (x + width).coerceIn(0, targetWidth),
                (y + height).coerceIn(0, targetHeight)
            )
        }
        val left = (normX * targetWidth).toInt().coerceIn(0, targetWidth - 40)
        val top = (normY * targetHeight).toInt().coerceIn(0, targetHeight - 40)
        val w = (normW * targetWidth).toInt().coerceIn(40, targetWidth - left)
        val h = (normH * targetHeight).toInt().coerceIn(40, targetHeight - top)
        return Rect(left, top, left + w, top + h)
    }

    companion object {
        fun defaultForScreen(width: Int, height: Int, density: Float): ScanZone {
            val safeW = if (width > 0) width else 1080
            val safeH = if (height > 0) height else 2400
            return ScanZone(
                x = (safeW * 0.05f).toInt(),
                y = (safeH * 0.14f).toInt(),
                width = (safeW * 0.90f).toInt(),
                height = (safeH * 0.24f).toInt(),
                screenWidth = safeW,
                screenHeight = safeH,
                densityScale = if (density > 0f) density else 1f,
                isConfigured = false
            )
        }
    }
}

enum class CommandType(val labelRu: String) {
    ANSWER("Ответ (/ans)"),
    SPECTATE("Слежка (/sp)"),
    PUNISHMENT("Наказание"),
    CUSTOM("Команда")
}

data class PendingCommand(
    val id: String = System.currentTimeMillis().toString(),
    val type: CommandType,
    val command: String,
    val playerNick: String? = null,
    val playerId: Int? = null,
    val reportId: String? = null,
    val violationCode: String? = null,
    val durationMinutes: Int? = null,
    val followUpCommand: String? = null,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class PatternConfig(
    val reportNodePattern: String = DEFAULT_REPORT_NODE_PATTERN,
    val admChatPattern: String = DEFAULT_ADM_CHAT_PATTERN,
    val admPrefixPattern: String = DEFAULT_ADM_PREFIX_PATTERN,
    val gameLinePattern: String = DEFAULT_GAME_LINE_PATTERN,
    val standaloneNumberPattern: String = DEFAULT_STANDALONE_NUMBER_PATTERN,
    val reportCountPattern: String = DEFAULT_REPORT_COUNT_PATTERN
) {
    companion object {
        const val DEFAULT_REPORT_NODE_PATTERN =
            """^\s*([A-Za-z0-9_]{3,28})\s*\[\s*(\d{1,5})\s*\]\s*[:\-–—]\s*(.+?)\s*$"""
        const val DEFAULT_ADM_CHAT_PATTERN =
            """^\s*(?:(?:\[[^\]]+\]|<[^>]+>|ADM|ADMIN|АДМ|АДМИН)\s*)?([A-Za-z0-9_]{3,28})\s*\[\s*(\d{1,5})\s*\]\s*(?:ответил[аи]?|answered|replied)\s*(?:игроку\s*)?([A-Za-z0-9_]{3,28})?\s*(?:\[\s*(\d{1,5})\s*\])?\s*[:\-–—]?\s*(.*)\s*$"""
        const val DEFAULT_ADM_PREFIX_PATTERN =
            """^\s*(?:\[\s*(?:A|ADM|ADMIN|ADMIN\s*CHAT|АДМ|АДМИН|REPORT|РЕПОРТ)\s*\]|\(\s*A\s*\)|[AА]\s*[:>])\s*"""
        const val DEFAULT_GAME_LINE_PATTERN =
            """^\s*([A-Za-z0-9_]{3,28})\s*\[\s*(\d{1,5})\s*\]\s*[:\-–—]\s*(.+)$"""
        const val DEFAULT_STANDALONE_NUMBER_PATTERN =
            """(?<!\w)(\d{1,5})(?!\w)"""
        const val DEFAULT_REPORT_COUNT_PATTERN =
            """(?:репорт(?:ов|ы|а)?|жалоб[аы]?|report[s]?|tickets?)\s*[:=\-]?\s*(\d{1,4})"""
    }
}

enum class KeyboardThemeMode(val labelRu: String) {
    OBSIDIAN("Obsidian"),
    GRAPHITE("Графит"),
    BLUE_NIGHT("Тёмно-синий")
}

data class AdminSettings(
    val scanZone: ScanZone? = null,
    val scannerEnabled: Boolean = false,
    val ocrEnabled: Boolean = true,
    val scanIntervalMs: Long = 1200L,
    val dedupEnabled: Boolean = true,
    val dedupWindowMs: Long = 30_000L,
    val showAnsweredReports: Boolean = false,
    val patterns: PatternConfig = PatternConfig(),
    val keyboardTheme: KeyboardThemeMode = KeyboardThemeMode.OBSIDIAN,
    val keyboardHeightDp: Int = 280,
    val keyboardShowReports: Boolean = true,
    val keyboardShowQuickReplies: Boolean = true,
    val panelEnabled: Boolean = false,
    val panelSizePercent: Int = 100,
    val panelAlphaPercent: Int = 94,
    val panelPosX: Int = 24,
    val panelPosY: Int = 260,
    val panelCompactMode: Boolean = false,
    val panelShowPunish: Boolean = true,
    val panelShowQuickPunish: Boolean = true,
    val panelShowPlayerPicker: Boolean = true,
    val panelShowSettings: Boolean = true,
    val activeFollowAnswerTemplate: String =
        "Доброго времени, администрация работает по вашему обращению."
)

data class TargetPlayer(
    val nickName: String,
    val playerId: Int,
    val reportId: String? = null,
    val messagePreview: String? = null,
    val isManual: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

data class ServiceStatus(
    val accessibilityConnected: Boolean = false,
    val ocrRunning: Boolean = false,
    val overlayPermissionGranted: Boolean = false,
    val notificationPermissionGranted: Boolean = false,
    val floatingPanelRunning: Boolean = false,
    val keyboardEnabled: Boolean = false,
    val keyboardSelected: Boolean = false,
    val lastOcrText: String = "",
    val lastScanTimestamp: Long = 0L,
    val lastError: String? = null,
    val chatFieldFocused: Boolean = false,
    val activeWindowPackage: String? = null,
    val activeReportCount: Int = 0
)
