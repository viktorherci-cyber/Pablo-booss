package com.example.report_detection

import com.example.core.DetectionSource
import com.example.core.PatternConfig
import com.example.core.ReportData
import com.example.core.ReportStatus
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern

/**
 * Compiled Regex cache + structured report detection system mirroring
 * the GTAndroid-style pipeline.
 */
object ReportDetector {

    // Shared regex cache keyed by raw pattern string + flags
    val PATTERN_CACHE: ConcurrentHashMap<String, Pattern> = ConcurrentHashMap()

    private const val MIN_NICK_LENGTH = 3
    private const val MAX_NICK_LENGTH = 28
    private const val MAX_PLAYER_ID = 99999

    private fun getCachedPattern(raw: String, fallback: String): Pattern {
        val candidate = raw.ifBlank { fallback }
        PATTERN_CACHE[candidate]?.let { return it }
        val compiled = try {
            Pattern.compile(candidate, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE)
        } catch (_: Exception) {
            Pattern.compile(fallback, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE)
        }
        PATTERN_CACHE[candidate] = compiled
        return compiled
    }

    fun REPORT_NODE_PATTERN(config: PatternConfig): Pattern =
        getCachedPattern(config.reportNodePattern, PatternConfig.DEFAULT_REPORT_NODE_PATTERN)

    fun ADM_CHAT_PATTERN(config: PatternConfig): Pattern =
        getCachedPattern(config.admChatPattern, PatternConfig.DEFAULT_ADM_CHAT_PATTERN)

    fun ADM_PREFIX_PATTERN(config: PatternConfig): Pattern =
        getCachedPattern(config.admPrefixPattern, PatternConfig.DEFAULT_ADM_PREFIX_PATTERN)

    fun GAME_LINE_PATTERN(config: PatternConfig): Pattern =
        getCachedPattern(config.gameLinePattern, PatternConfig.DEFAULT_GAME_LINE_PATTERN)

    fun STANDALONE_NUMBER_PATTERN(config: PatternConfig): Pattern =
        getCachedPattern(config.standaloneNumberPattern, PatternConfig.DEFAULT_STANDALONE_NUMBER_PATTERN)

    fun REPORT_COUNT_PATTERN(config: PatternConfig): Pattern =
        getCachedPattern(config.reportCountPattern, PatternConfig.DEFAULT_REPORT_COUNT_PATTERN)

    /**
     * Cleans OCR/Accessibility artifacts, zero-width symbols, SAMP/CRMP hex color tags
     * like {FFFFFF} or FF00AA, and repeated whitespace.
     */
    fun cleanReportText(raw: String): String {
        return raw
            .replace(Regex("\\{[0-9A-Fa-f]{6}}"), "")
            .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace('\t', ' ')
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    /**
     * Extracts a validated player ID from a report/help line or returns null if the line
     * doesn't match a real player ID structure.
     */
    fun extractHelpPlayerId(rawLine: String, config: PatternConfig = PatternConfig()): Int? {
        val cleaned = cleanReportText(rawLine)
        if (cleaned.isBlank()) return null

        val reportMatcher = REPORT_NODE_PATTERN(config).matcher(cleaned)
        if (reportMatcher.matches()) {
            val id = reportMatcher.group(2)?.toIntOrNull()
            if (isValidPlayerId(id)) return id
        }

        val admMatcher = ADM_CHAT_PATTERN(config).matcher(cleaned)
        if (admMatcher.matches()) {
            // Prefer the target player's ID if present in group 4, else null
            val targetId = admMatcher.group(4)?.toIntOrNull()
            if (isValidPlayerId(targetId)) return targetId
        }

        val gameMatcher = GAME_LINE_PATTERN(config).matcher(cleaned)
        if (gameMatcher.matches()) {
            val id = gameMatcher.group(2)?.toIntOrNull()
            if (isValidPlayerId(id)) return id
        }

        return null
    }

    /**
     * Detects report counter text such as "Репорты: 5" or "Reports: 3".
     */
    fun extractReportCount(rawText: String, config: PatternConfig = PatternConfig()): Int? {
        val cleaned = cleanReportText(rawText)
        val matcher = REPORT_COUNT_PATTERN(config).matcher(cleaned)
        return if (matcher.find()) matcher.group(1)?.toIntOrNull() else null
    }

    /**
     * Parses a single line strictly into a ReportData object or returns null if it does
     * not match a genuine report format (prevents false positives like random "[123]" text).
     */
    fun parseLine(
        rawLine: String,
        config: PatternConfig,
        source: DetectionSource,
        showAnsweredReports: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): ReportData? {
        val cleaned = cleanReportText(rawLine)
        if (cleaned.length < 7) return null

        // 1. Check if this is an admin answer line: "Admin_Name[12] ответил Viktor_Baran[38]: ..."
        val admMatcher = ADM_CHAT_PATTERN(config).matcher(cleaned)
        if (admMatcher.matches()) {
            if (!showAnsweredReports) return null
            val adminNick = admMatcher.group(1)?.trim().orEmpty()
            val targetNick = admMatcher.group(3)?.trim().orEmpty()
            val targetId = admMatcher.group(4)?.toIntOrNull()
            val replyBody = admMatcher.group(5)?.trim().orEmpty()
            if (isValidNick(targetNick) && isValidPlayerId(targetId)) {
                val msg = if (replyBody.isNotBlank()) "Ответ $adminNick: $replyBody" else "Отвечено администратором $adminNick"
                val reportId = buildReportId(targetNick, targetId!!, msg)
                return ReportData(
                    reportId = reportId,
                    nickName = targetNick,
                    playerId = targetId,
                    messageText = msg,
                    rawLine = cleaned,
                    detectedAt = nowMs,
                    status = ReportStatus.ANSWERED,
                    source = source,
                    answeredByAdmin = adminNick
                )
            }
            return null
        }

        // 2. Strip optional admin/report prefix like "[REPORT] ", "[A] ", "[ADM] "
        val prefixMatcher = ADM_PREFIX_PATTERN(config).matcher(cleaned)
        val withoutPrefix = if (prefixMatcher.find()) {
            cleaned.substring(prefixMatcher.end()).trim()
        } else {
            cleaned
        }

        // 3. Reject obvious standalone numbers or system chatter
        val pureNumber = STANDALONE_NUMBER_PATTERN(config).matcher(withoutPrefix)
        if (pureNumber.matches()) return null

        // 4. Match strict REPORT_NODE_PATTERN: Nick_Name[38]: Message
        val matcher = REPORT_NODE_PATTERN(config).matcher(withoutPrefix)
        if (!matcher.matches()) return null

        val nick = matcher.group(1)?.trim().orEmpty()
        val id = matcher.group(2)?.toIntOrNull()
        val message = matcher.group(3)?.trim().orEmpty()

        // Strict structural validation
        if (!isValidNick(nick)) return null
        if (!isValidPlayerId(id)) return null
        if (message.length < 2) return null
        if (isIgnoredSystemPrefix(nick)) return null

        val validId = id!!
        return ReportData(
            reportId = buildReportId(nick, validId, message),
            nickName = nick,
            playerId = validId,
            messageText = message,
            rawLine = cleaned,
            detectedAt = nowMs,
            status = ReportStatus.NEW,
            source = source
        )
    }

    fun isValidRegex(pattern: String): Boolean {
        if (pattern.isBlank()) return false
        return try {
            Pattern.compile(pattern)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun isValidNick(nick: String): Boolean {
        if (nick.length !in MIN_NICK_LENGTH..MAX_NICK_LENGTH) return false
        // Must contain at least one letter (rejects purely numeric strings like "1234[5]: test")
        if (nick.none { it.isLetter() }) return false
        return nick.all { it.isLetterOrDigit() || it == '_' }
    }

    private fun isValidPlayerId(id: Int?): Boolean = id != null && id in 0..MAX_PLAYER_ID

    private fun isIgnoredSystemPrefix(nick: String): Boolean {
        val lower = nick.lowercase()
        return lower in setOf("sms", "gps", "info", "server", "system", "radio", "news", "time", "date")
    }

    fun buildReportId(nick: String, playerId: Int, message: String): String {
        val normalized = "${nick.lowercase()}|$playerId|${message.lowercase().replace(Regex("\\s+"), " ").trim()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
