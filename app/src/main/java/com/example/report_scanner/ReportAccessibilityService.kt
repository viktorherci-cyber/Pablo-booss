package com.example.report_scanner

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.core.AdminToolsHub
import com.example.core.DetectionSource
import com.example.core.TextNodeSnapshot

/**
 * Primary report detection source using Android AccessibilityService.
 * Strictly reads text nodes that intersect the user-configured scan zone.
 * Note: Games rendered in OpenGL/Vulkan canvases (like Grand Mobile) may expose
 * limited nodes, in which case the OCR fallback (ReportScannerService) handles detection.
 */
class ReportAccessibilityService : AccessibilityService() {

    private var lastScanTimeMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        AdminToolsHub.init(applicationContext)
        AdminToolsHub.updateServiceStatus { it.copy(accessibilityConnected = true) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString()
        // Ignore our own app UI so typing/testing inside Admin Tools doesn't falsely trigger itself
        if (pkg == packageName) return

        val settings = AdminToolsHub.settings.value
        val focusedChat = isEditableInputFocused(event)
        AdminToolsHub.updateServiceStatus {
            it.copy(
                accessibilityConnected = true,
                activeWindowPackage = pkg ?: it.activeWindowPackage,
                chatFieldFocused = focusedChat
            )
        }

        if (!settings.scannerEnabled) return

        val now = System.currentTimeMillis()
        if (now - lastScanTimeMs < settings.scanIntervalMs.coerceAtLeast(350L)) return
        lastScanTimeMs = now

        val root = rootInActiveWindow ?: return
        try {
            val metrics = ScreenMetricsHelper.getCurrentMetrics(this)
            val zoneRect = settings.scanZone?.toRectForScreen(metrics.widthPx, metrics.heightPx)

            val allSnapshots = mutableListOf<TextNodeSnapshot>()
            collectNodeSnapshots(root, allSnapshots, depth = 0)

            val zoneSnapshots = AdminToolsHub.reportProcessor.collectTextsInArea(allSnapshots, zoneRect)
            if (zoneSnapshots.isNotEmpty()) {
                val lines = zoneSnapshots.map { it.text }
                AdminToolsHub.processIncomingLines(lines, DetectionSource.ACCESSIBILITY)
            }
        } catch (e: Exception) {
            AdminToolsHub.updateServiceStatus {
                it.copy(lastError = "Accessibility: ${e.message ?: "ошибка чтения узлов"}")
            }
        }
    }

    override fun onInterrupt() {
        AdminToolsHub.updateServiceStatus { it.copy(accessibilityConnected = false) }
    }

    override fun onDestroy() {
        AdminToolsHub.updateServiceStatus { it.copy(accessibilityConnected = false) }
        super.onDestroy()
    }

    private fun isEditableInputFocused(event: AccessibilityEvent): Boolean {
        val src = event.source
        return if (src != null) {
            src.isEditable || src.className?.toString()?.contains("EditText", ignoreCase = true) == true
        } else {
            val className = event.className?.toString().orEmpty()
            className.contains("EditText", ignoreCase = true)
        }
    }

    private fun collectNodeSnapshots(
        node: AccessibilityNodeInfo?,
        out: MutableList<TextNodeSnapshot>,
        depth: Int
    ) {
        if (node == null || depth > 20 || out.size >= 250) return
        val rect = Rect()
        node.getBoundsInScreen(rect)

        val text = node.text?.toString()
        val desc = node.contentDescription?.toString()
        if (!text.isNullOrBlank() && !rect.isEmpty) {
            out.add(TextNodeSnapshot(text = text, bounds = rect))
        } else if (!desc.isNullOrBlank() && !rect.isEmpty) {
            out.add(TextNodeSnapshot(text = desc, bounds = rect))
        }

        val count = node.childCount
        for (i in 0 until count) {
            val child = node.getChild(i) ?: continue
            collectNodeSnapshots(child, out, depth + 1)
        }
    }
}
