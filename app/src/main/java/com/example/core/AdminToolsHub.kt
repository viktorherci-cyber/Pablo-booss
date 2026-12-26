package com.example.core

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import com.example.command_manager.CommandManager
import com.example.database.ActionLogEntity
import com.example.database.AdminToolsDatabase
import com.example.database.AdminToolsRepository
import com.example.database.PunishmentTemplateEntity
import com.example.database.QuickReplyEntity
import com.example.report_processing.ReportProcessor
import com.example.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Process-wide reactive hub connecting AccessibilityService, OCR Scanner Service,
 * ZoneSelectorOverlayService, FloatingAdminPanelService, AdminKeyboardService,
 * Room Database, and DataStore Settings.
 */
object AdminToolsHub {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var appContext: Context
        private set
    lateinit var repository: AdminToolsRepository
        private set
    lateinit var settingsStore: SettingsStore
        private set

    val reportProcessor = ReportProcessor()
    val commandManager = CommandManager()

    private val _settings = MutableStateFlow(AdminSettings())
    val settings: StateFlow<AdminSettings> = _settings.asStateFlow()

    private val _serviceStatus = MutableStateFlow(ServiceStatus())
    val serviceStatus: StateFlow<ServiceStatus> = _serviceStatus.asStateFlow()

    private val _targetPlayer = MutableStateFlow<TargetPlayer?>(null)
    val targetPlayer: StateFlow<TargetPlayer?> = _targetPlayer.asStateFlow()

    private val _historyReports = MutableStateFlow<List<ReportData>>(emptyList())
    val historyReports: StateFlow<List<ReportData>> = _historyReports.asStateFlow()

    private val _quickReplies = MutableStateFlow<List<QuickReplyEntity>>(emptyList())
    val quickReplies: StateFlow<List<QuickReplyEntity>> = _quickReplies.asStateFlow()

    private val _punishments = MutableStateFlow<List<PunishmentTemplateEntity>>(emptyList())
    val punishments: StateFlow<List<PunishmentTemplateEntity>> = _punishments.asStateFlow()

    private val _actionLogs = MutableStateFlow<List<ActionLogEntity>>(emptyList())
    val actionLogs: StateFlow<List<ActionLogEntity>> = _actionLogs.asStateFlow()

    val activeReports: StateFlow<List<ReportData>> = reportProcessor.currentReports

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            appContext = context.applicationContext
            val db = AdminToolsDatabase.getInstance(appContext)
            repository = AdminToolsRepository(db)
            settingsStore = SettingsStore(appContext)
            initialized = true

            scope.launch {
                repository.ensureDefaultsSeeded()
            }
            scope.launch {
                settingsStore.settingsFlow.collect { s ->
                    _settings.value = s
                    reportProcessor.REPORT_DEDUP_WINDOW_MS = s.dedupWindowMs
                }
            }
            scope.launch {
                repository.reportsHistory.collect { _historyReports.value = it }
            }
            scope.launch {
                repository.quickReplies.collect { _quickReplies.value = it }
            }
            scope.launch {
                repository.punishments.collect { _punishments.value = it }
            }
            scope.launch {
                repository.actionLogs.collect { _actionLogs.value = it }
            }
            refreshSystemPermissions()
        }
    }

    /**
     * Central ingestion entry point for both AccessibilityService, MediaProjection OCR,
     * and the Scanner screen's real line tester.
     */
    fun processIncomingLines(
        rawLines: List<String>,
        source: DetectionSource,
        forceProcess: Boolean = false
    ): List<ReportData> {
        val currentSettings = _settings.value
        val newReports = reportProcessor.checkReports(
            rawLines = rawLines,
            settings = currentSettings,
            source = source,
            forceProcess = forceProcess
        )

        val now = System.currentTimeMillis()
        updateServiceStatus {
            it.copy(
                lastScanTimestamp = now,
                lastOcrText = if (source == DetectionSource.OCR) {
                    rawLines.joinToString("\n").take(600)
                } else it.lastOcrText,
                activeReportCount = reportProcessor.currentReports.value.size
            )
        }

        if (newReports.isNotEmpty()) {
            // Auto-update active target player if none is manually locked
            val latest = newReports.last()
            if (_targetPlayer.value == null || _targetPlayer.value?.isManual == false) {
                _targetPlayer.value = TargetPlayer(
                    nickName = latest.nickName,
                    playerId = latest.playerId,
                    reportId = latest.reportId,
                    messagePreview = latest.messageText,
                    isManual = false
                )
            }
            scope.launch {
                newReports.forEach { repository.upsertReport(it) }
            }
        }

        return newReports
    }

    fun selectTargetFromReport(report: ReportData) {
        _targetPlayer.value = TargetPlayer(
            nickName = report.nickName,
            playerId = report.playerId,
            reportId = report.reportId,
            messagePreview = report.messageText,
            isManual = false
        )
    }

    fun setManualTargetPlayer(playerId: Int, nickName: String = "Игрок #$playerId") {
        _targetPlayer.value = TargetPlayer(
            nickName = nickName.ifBlank { "Игрок #$playerId" },
            playerId = playerId,
            reportId = null,
            messagePreview = "Выбрано вручную",
            isManual = true
        )
    }

    fun markReportStatus(reportId: String, status: ReportStatus, actionNote: String? = null) {
        reportProcessor.updateStatus(reportId, status, actionNote)
        updateServiceStatus { it.copy(activeReportCount = reportProcessor.currentReports.value.size) }
        scope.launch {
            repository.updateReportStatus(reportId, status, actionNote)
        }
    }

    fun dismissReport(reportId: String) {
        markReportStatus(reportId, ReportStatus.CLOSED, "Пропущен")
        reportProcessor.removeReport(reportId, keepInDedup = true)
        updateServiceStatus { it.copy(activeReportCount = reportProcessor.currentReports.value.size) }
    }

    fun recordAdminAction(
        reportId: String?,
        playerNick: String?,
        playerId: Int?,
        title: String,
        command: String
    ) {
        scope.launch {
            repository.logAction(reportId, playerNick, playerId, title, command)
            if (!reportId.isNullOrBlank()) {
                repository.updateReportStatus(reportId, ReportStatus.ANSWERED, "$title: $command")
            }
        }
    }

    fun updateServiceStatus(transform: (ServiceStatus) -> ServiceStatus) {
        _serviceStatus.value = transform(_serviceStatus.value)
    }

    fun refreshSystemPermissions() {
        if (!initialized) return
        val overlayGranted = Settings.canDrawOverlays(appContext)
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val accessibilityOn = isAccessibilityServiceEnabled(appContext)
        val (kbEnabled, kbSelected) = checkKeyboardStatus(appContext)

        updateServiceStatus {
            it.copy(
                overlayPermissionGranted = overlayGranted,
                notificationPermissionGranted = notifGranted,
                accessibilityConnected = it.accessibilityConnected || accessibilityOn,
                keyboardEnabled = kbEnabled,
                keyboardSelected = kbSelected,
                activeReportCount = reportProcessor.currentReports.value.size
            )
        }
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return enabledServices.any {
            it.resolveInfo.serviceInfo.packageName == context.packageName &&
                it.resolveInfo.serviceInfo.name.endsWith("ReportAccessibilityService")
        }
    }

    private fun checkKeyboardStatus(context: Context): Pair<Boolean, Boolean> {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            ?: return false to false
        val enabled = imm.enabledInputMethodList.any { it.packageName == context.packageName }
        val defaultIme = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ).orEmpty()
        val selected = defaultIme.startsWith(context.packageName)
        return enabled to selected
    }
}
