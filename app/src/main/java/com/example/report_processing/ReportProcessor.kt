package com.example.report_processing

import android.graphics.Rect
import com.example.core.AdminSettings
import com.example.core.DetectionSource
import com.example.core.ReportData
import com.example.core.ReportStatus
import com.example.core.TextNodeSnapshot
import com.example.report_detection.ReportDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Unified processing pipeline handling area filtering, deduplication window,
 * seen/handled report tracking, and active report queue management.
 */
class ReportProcessor {

    companion object {
        const val DEFAULT_REPORT_DEDUP_WINDOW_MS = 30_000L
        const val MAX_ACTIVE_REPORTS = 40
    }

    @Volatile
    var REPORT_DEDUP_WINDOW_MS: Long = DEFAULT_REPORT_DEDUP_WINDOW_MS

    // Tracks already seen/handled report IDs mapped to timestamp when first seen/handled
    val handled_reports_set: ConcurrentHashMap<String, Long> = ConcurrentHashMap()

    // Mutable backing list of currently active reports
    private val _currentReports = MutableStateFlow<List<ReportData>>(emptyList())
    val currentReports: StateFlow<List<ReportData>> = _currentReports.asStateFlow()

    private var lastRawSnapshotHash: Int = 0

    /**
     * Collects only those text snapshots whose bounds intersect the user-selected scan zone.
     */
    fun collectTextsInArea(
        nodes: List<TextNodeSnapshot>,
        scanZoneRect: Rect?
    ): List<TextNodeSnapshot> {
        if (nodes.isEmpty()) return emptyList()
        if (scanZoneRect == null || scanZoneRect.isEmpty) return nodes
        return nodes.filter { snapshot ->
            val cleaned = ReportDetector.cleanReportText(snapshot.text)
            cleaned.isNotBlank() && Rect.intersects(scanZoneRect, snapshot.bounds)
        }
    }

    /**
     * Processes candidate lines from Accessibility or OCR, enforces deduplication window,
     * ignores unchanged frames, updates currentReports, and returns only newly detected reports.
     */
    @Synchronized
    fun checkReports(
        rawLines: List<String>,
        settings: AdminSettings,
        source: DetectionSource,
        forceProcess: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): List<ReportData> {
        REPORT_DEDUP_WINDOW_MS = settings.dedupWindowMs

        val cleanedLines = rawLines
            .flatMap { it.split('\n', '\r') }
            .map { ReportDetector.cleanReportText(it) }
            .filter { it.isNotBlank() }

        if (cleanedLines.isEmpty()) return emptyList()

        // Skip unchanged text frames to save CPU/RAM
        val frameHash = cleanedLines.joinToString("\n").hashCode()
        if (!forceProcess && frameHash == lastRawSnapshotHash) {
            return emptyList()
        }
        lastRawSnapshotHash = frameHash

        pruneExpiredHandled(nowMs)

        val newlyDetected = mutableListOf<ReportData>()
        val activeMap = _currentReports.value.associateBy { it.reportId }.toMutableMap()

        for (line in cleanedLines) {
            val parsed = ReportDetector.parseLine(
                rawLine = line,
                config = settings.patterns,
                source = source,
                showAnsweredReports = settings.showAnsweredReports,
                nowMs = nowMs
            ) ?: continue

            if (settings.dedupEnabled && isReportSeen(parsed.reportId, nowMs)) {
                continue
            }

            // Record in handled_reports_set to block repeats within the dedup window
            handled_reports_set[parsed.reportId] = nowMs
            activeMap[parsed.reportId] = parsed
            newlyDetected.add(parsed)
        }

        if (newlyDetected.isNotEmpty()) {
            _currentReports.value = activeMap.values
                .sortedBy { it.detectedAt }
                .takeLast(MAX_ACTIVE_REPORTS)
        }

        return newlyDetected
    }

    /**
     * Checks whether a report ID is still inside the deduplication window or currently active.
     */
    fun isReportSeen(reportId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val seenAt = handled_reports_set[reportId]
        if (seenAt != null && (nowMs - seenAt) < REPORT_DEDUP_WINDOW_MS) {
            return true
        }
        return _currentReports.value.any { it.reportId == reportId && it.status != ReportStatus.CLOSED }
    }

    /**
     * Updates the status of a report in the active queue (e.g. FOLLOWING / ANSWERED / CLOSED).
     */
    @Synchronized
    fun updateStatus(reportId: String, status: ReportStatus, actionNote: String? = null) {
        val updated = _currentReports.value.map { item ->
            if (item.reportId == reportId) {
                val actions = if (!actionNote.isNullOrBlank() && actionNote !in item.adminActions) {
                    item.adminActions + actionNote
                } else {
                    item.adminActions
                }
                item.copy(status = status, adminActions = actions)
            } else {
                item
            }
        }
        _currentReports.value = updated
        // Keep closed reports inside dedup set so they don't immediately re-appear while still on screen
        if (status == ReportStatus.CLOSED || status == ReportStatus.ANSWERED) {
            handled_reports_set[reportId] = System.currentTimeMillis()
        }
    }

    /**
     * Removes a report from the active queue (dismissed/skipped or expired).
     */
    @Synchronized
    fun removeReport(reportId: String, keepInDedup: Boolean = true) {
        _currentReports.value = _currentReports.value.filterNot { it.reportId == reportId }
        if (keepInDedup) {
            handled_reports_set[reportId] = System.currentTimeMillis()
        } else {
            handled_reports_set.remove(reportId)
        }
    }

    @Synchronized
    fun clearActiveQueue() {
        _currentReports.value = emptyList()
    }

    @Synchronized
    fun resetDedupCache() {
        handled_reports_set.clear()
        lastRawSnapshotHash = 0
    }

    private fun pruneExpiredHandled(nowMs: Long) {
        val expiryThreshold = maxOf(REPORT_DEDUP_WINDOW_MS * 2L, 60_000L)
        val iterator = handled_reports_set.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowMs - entry.value > expiryThreshold) {
                iterator.remove()
            }
        }
    }
}
