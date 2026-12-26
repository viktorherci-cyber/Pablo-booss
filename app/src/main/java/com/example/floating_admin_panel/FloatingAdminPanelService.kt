package com.example.floating_admin_panel

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.core.AdminSettings
import com.example.core.AdminToolsHub
import com.example.core.ReportStatus
import com.example.core.TargetPlayer
import com.example.database.PunishmentTemplateEntity
import com.example.punishment_system.PunishmentManager
import com.example.punishment_system.PunishmentPreview
import com.example.report_scanner.NotificationHelper
import com.example.report_scanner.ScreenMetricsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * COMPLETELY INDEPENDENT Android Overlay Window service for the floating ADMIN panel.
 * Exists outside AdminKeyboardService and remains available directly over Grand Mobile RP
 * even when the keyboard is completely closed.
 */
class FloatingAdminPanelService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_FLOATING_PANEL"
        const val ACTION_STOP = "com.example.action.STOP_FLOATING_PANEL"

        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, FloatingAdminPanelService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
            return true
        }

        fun stopIntent(context: Context): Intent =
            Intent(context, FloatingAdminPanelService::class.java).apply { action = ACTION_STOP }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingAdminPanelService::class.java))
        }
    }

    private enum class PanelViewMode {
        COLLAPSED,
        MENU,
        PUNISH_VIOLATIONS,
        PUNISH_TIME,
        PUNISH_PREVIEW,
        QUICK_PUNISH,
        SELECT_PLAYER
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var windowManager: WindowManager

    private var overlayView: View? = null
    private var windowParams: WindowManager.LayoutParams? = null

    private var currentMode: PanelViewMode = PanelViewMode.COLLAPSED
    private var currentSettings: AdminSettings = AdminSettings()
    private var currentTarget: TargetPlayer? = null
    private var currentTemplates: List<PunishmentTemplateEntity> = emptyList()
    private var selectedTemplate: PunishmentTemplateEntity? = null
    private var selectedDuration: Int = 40
    private var activePreview: PunishmentPreview? = null

    private var bubbleX = 24
    private var bubbleY = 260

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AdminToolsHub.init(applicationContext)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Нужно разрешение «Поверх других приложений»", Toast.LENGTH_SHORT).show()
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()
        AdminToolsHub.updateServiceStatus { it.copy(floatingPanelRunning = true) }

        val initial = AdminToolsHub.settings.value
        currentSettings = initial
        bubbleX = initial.panelPosX
        bubbleY = initial.panelPosY
        currentTarget = AdminToolsHub.targetPlayer.value
        currentTemplates = AdminToolsHub.punishments.value

        if (overlayView == null) {
            renderOverlay()
            observeState()
        }

        return START_STICKY
    }

    private fun startAsForeground() {
        val notif = NotificationHelper.buildPanelNotification(this, stopIntent(this))
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NotificationHelper.NOTIF_ID_PANEL, notif, fgsType)
    }

    private fun observeState() {
        scope.launch {
            combine(
                AdminToolsHub.settings,
                AdminToolsHub.targetPlayer,
                AdminToolsHub.punishments
            ) { s, t, p -> Triple(s, t, p) }.collect { (settings, target, templates) ->
                val needsRedraw = currentSettings.panelSizePercent != settings.panelSizePercent ||
                    currentSettings.panelAlphaPercent != settings.panelAlphaPercent ||
                    currentSettings.panelCompactMode != settings.panelCompactMode ||
                    currentSettings.panelShowPunish != settings.panelShowPunish ||
                    currentSettings.panelShowQuickPunish != settings.panelShowQuickPunish ||
                    currentSettings.panelShowPlayerPicker != settings.panelShowPlayerPicker ||
                    currentSettings.panelShowSettings != settings.panelShowSettings ||
                    currentTarget != target ||
                    currentTemplates != templates

                currentSettings = settings
                currentTarget = target
                currentTemplates = templates

                if (needsRedraw && overlayView != null) {
                    renderOverlay()
                }
            }
        }
    }

    private fun scaleFactor(): Float = (currentSettings.panelSizePercent / 100f).coerceIn(0.7f, 1.4f)
    private fun alphaFloat(): Float = (currentSettings.panelAlphaPercent / 100f).coerceIn(0.4f, 1.0f)

    private fun dp(value: Int): Int {
        val scaled = value * scaleFactor()
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, scaled, resources.displayMetrics).toInt()
    }

    private fun sp(value: Float): Float = value * scaleFactor()

    private fun removeOverlay() {
        overlayView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        overlayView = null
    }

    private fun renderOverlay() {
        removeOverlay()

        val focusable = currentMode == PanelViewMode.SELECT_PLAYER
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = bubbleX
            y = bubbleY
            alpha = alphaFloat()
        }

        val view = when (currentMode) {
            PanelViewMode.COLLAPSED -> buildCollapsedBubble(lp)
            PanelViewMode.MENU -> buildMainMenuCard(lp)
            PanelViewMode.PUNISH_VIOLATIONS -> buildViolationsPicker(lp)
            PanelViewMode.PUNISH_TIME -> buildTimePicker(lp)
            PanelViewMode.PUNISH_PREVIEW -> buildPreviewCard(lp)
            PanelViewMode.QUICK_PUNISH -> buildQuickPunishCard(lp)
            PanelViewMode.SELECT_PLAYER -> buildPlayerPickerCard(lp)
        }

        windowParams = lp
        overlayView = view
        try {
            windowManager.addView(view, lp)
        } catch (e: Exception) {
            AdminToolsHub.updateServiceStatus {
                it.copy(lastError = "Ошибка Overlay: ${e.message ?: "нет доступа"}")
            }
            stopSelf()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragListener(handle: View, lp: WindowManager.LayoutParams, onClick: (() -> Unit)? = null) {
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        handle.setOnTouchListener { _, event ->
            val metrics = ScreenMetricsHelper.getCurrentMetrics(this)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initX = lp.x
                    initY = lp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) moved = true
                    lp.x = (initX + dx).coerceIn(0, (metrics.widthPx - 80).coerceAtLeast(0))
                    lp.y = (initY + dy).coerceIn(0, (metrics.heightPx - 80).coerceAtLeast(0))
                    bubbleX = lp.x
                    bubbleY = lp.y
                    try { windowManager.updateViewLayout(overlayView, lp) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        onClick?.invoke()
                    } else {
                        scope.launch {
                            AdminToolsHub.settingsStore.updatePanelSettings(posX = bubbleX, posY = bubbleY)
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun buildCollapsedBubble(lp: WindowManager.LayoutParams): View {
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            elevation = dp(8).toFloat()
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E8101622"))
                setStroke(dp(2), Color.parseColor("#3B82F6"))
                cornerRadius = dp(24).toFloat()
            }
        }

        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (currentTarget != null) Color.parseColor("#22C55E") else Color.parseColor("#38BDF8"))
            }
        }
        pill.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(8) })

        val label = TextView(this).apply {
            text = if (currentSettings.panelCompactMode) {
                if (currentTarget != null) "A·${currentTarget!!.playerId}" else "ADM"
            } else {
                if (currentTarget != null) "ADMIN [${currentTarget!!.playerId}]" else "ADMIN"
            }
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(12.5f))
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        pill.addView(label)

        attachDragListener(pill, lp) {
            currentMode = PanelViewMode.MENU
            renderOverlay()
        }
        return pill
    }

    private fun cardShell(title: String, lp: WindowManager.LayoutParams, showBack: Boolean = false): Pair<LinearLayout, LinearLayout> {
        val cardWidth = if (currentSettings.panelCompactMode) dp(238) else dp(276)
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            minimumWidth = cardWidth
            setPadding(dp(12), dp(10), dp(12), dp(12))
            elevation = dp(10).toFloat()
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F20F1624"))
                setStroke(dp(1), Color.parseColor("#2B3B59"))
                cornerRadius = dp(16).toFloat()
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }

        if (showBack) {
            val backBtn = miniHeaderBtn("←") {
                currentMode = PanelViewMode.MENU
                renderOverlay()
            }
            header.addView(backBtn, LinearLayout.LayoutParams(dp(36), dp(34)).apply { marginEnd = dp(6) })
        }

        val titleView = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(13.5f))
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(titleView)

        val minBtn = miniHeaderBtn("—") {
            currentMode = PanelViewMode.COLLAPSED
            renderOverlay()
        }
        header.addView(minBtn, LinearLayout.LayoutParams(dp(34), dp(32)).apply { marginEnd = dp(4) })

        val closeBtn = miniHeaderBtn("×", bgHex = "#311419", textHex = "#FCA5A5") {
            scope.launch {
                AdminToolsHub.settingsStore.updatePanelSettings(enabled = false)
            }
            stopSelf()
        }
        header.addView(closeBtn, LinearLayout.LayoutParams(dp(34), dp(32)))

        attachDragListener(header, lp, onClick = null)
        outer.addView(header, LinearLayout.LayoutParams(cardWidth - dp(24), LinearLayout.LayoutParams.WRAP_CONTENT))

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        outer.addView(body, LinearLayout.LayoutParams(cardWidth - dp(24), LinearLayout.LayoutParams.WRAP_CONTENT))

        return outer to body
    }

    private fun buildMainMenuCard(lp: WindowManager.LayoutParams): View {
        val (outer, body) = cardShell("ADMIN PANEL", lp)

        // Current target banner
        body.addView(targetBanner())

        if (currentSettings.panelShowPunish) {
            body.addView(menuButton("Наказать", "#2563EB") {
                if (currentTarget == null) {
                    Toast.makeText(this, "Сначала выберите ID игрока", Toast.LENGTH_SHORT).show()
                    currentMode = PanelViewMode.SELECT_PLAYER
                } else {
                    currentMode = PanelViewMode.PUNISH_VIOLATIONS
                }
                renderOverlay()
            })
        }

        if (currentSettings.panelShowQuickPunish) {
            body.addView(menuButton("Быстрые наказания", "#1E293B") {
                if (currentTarget == null) {
                    Toast.makeText(this, "Сначала выберите ID игрока", Toast.LENGTH_SHORT).show()
                    currentMode = PanelViewMode.SELECT_PLAYER
                } else {
                    currentMode = PanelViewMode.QUICK_PUNISH
                }
                renderOverlay()
            })
        }

        if (currentSettings.panelShowPlayerPicker) {
            body.addView(menuButton("Выбрать игрока", "#1E293B") {
                currentMode = PanelViewMode.SELECT_PLAYER
                renderOverlay()
            })
        }

        if (currentSettings.panelShowSettings) {
            body.addView(menuButton("Настройки", "#172033") {
                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra("open_route", "settings")
                }
                startActivity(intent)
                currentMode = PanelViewMode.COLLAPSED
                renderOverlay()
            })
        }

        body.addView(menuButton("Свернуть панель", "#111827", "#94A3B8") {
            currentMode = PanelViewMode.COLLAPSED
            renderOverlay()
        })

        return outer
    }

    private fun buildViolationsPicker(lp: WindowManager.LayoutParams): View {
        val (outer, body) = cardShell("Нарушение", lp, showBack = true)
        body.addView(targetBanner())

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        if (currentTemplates.isEmpty()) {
            list.addView(mutedNote("Шаблоны не настроены. Добавьте их в разделе «Наказания»."))
        } else {
            currentTemplates.forEach { tpl ->
                list.addView(menuButton("${tpl.code} — ${tpl.name} (${tpl.defaultMinutes}м)", "#1A253B") {
                    selectedTemplate = tpl
                    selectedDuration = tpl.defaultMinutes
                    currentMode = PanelViewMode.PUNISH_TIME
                    renderOverlay()
                })
            }
        }
        scroll.addView(list)
        body.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(220)))
        return outer
    }

    private fun buildTimePicker(lp: WindowManager.LayoutParams): View {
        val tpl = selectedTemplate
        val target = currentTarget
        if (tpl == null || target == null) {
            currentMode = PanelViewMode.MENU
            return buildMainMenuCard(lp)
        }

        val (outer, body) = cardShell("Время: ${tpl.code}", lp, showBack = true)
        body.addView(targetBanner())

        val rowScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        PunishmentManager.PRESET_DURATIONS.forEach { mins ->
            val isSel = mins == selectedDuration
            val chip = Button(this).apply {
                text = "${mins}м"
                isAllCaps = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(11.5f))
                setTextColor(if (isSel) Color.WHITE else Color.parseColor("#CBD5E1"))
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply {
                    setColor(if (isSel) Color.parseColor("#2563EB") else Color.parseColor("#1E293B"))
                    cornerRadius = dp(8).toFloat()
                }
                setOnClickListener {
                    selectedDuration = mins
                    activePreview = PunishmentManager.buildPreview(target, tpl, selectedDuration)
                    currentMode = PanelViewMode.PUNISH_PREVIEW
                    renderOverlay()
                }
            }
            chipRow.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)).apply {
                marginEnd = dp(6)
            })
        }
        rowScroll.addView(chipRow)
        body.addView(rowScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })

        // Custom step controls
        val stepRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val minusBtn = menuButton("-10", "#1E293B") {
            selectedDuration = (selectedDuration - 10).coerceAtLeast(5)
            renderOverlay()
        }
        val valueTv = TextView(this).apply {
            text = "$selectedDuration мин"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(14f))
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        val plusBtn = menuButton("+10", "#1E293B") {
            selectedDuration = (selectedDuration + 10).coerceAtMost(999)
            renderOverlay()
        }
        stepRow.addView(minusBtn, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(6) })
        stepRow.addView(valueTv, LinearLayout.LayoutParams(0, dp(40), 1.3f))
        stepRow.addView(plusBtn, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(6) })
        body.addView(stepRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })

        body.addView(menuButton("Перейти к проверке", "#2563EB") {
            activePreview = PunishmentManager.buildPreview(target, tpl, selectedDuration)
            currentMode = PanelViewMode.PUNISH_PREVIEW
            renderOverlay()
        })

        return outer
    }

    private fun buildPreviewCard(lp: WindowManager.LayoutParams): View {
        val preview = activePreview
        if (preview == null) {
            currentMode = PanelViewMode.MENU
            return buildMainMenuCard(lp)
        }

        val (outer, body) = cardShell("Подтверждение наказания", lp, showBack = true)

        val infoBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B1120"))
                setStroke(dp(1), Color.parseColor("#3B82F6"))
                cornerRadius = dp(10).toFloat()
            }
        }
        infoBox.addView(previewLine("Игрок: ${preview.playerNick}"))
        infoBox.addView(previewLine("ID: ${preview.playerId}"))
        infoBox.addView(previewLine("Нарушение: ${preview.template.code} (${preview.template.name})"))
        infoBox.addView(previewLine("Время: ${preview.durationMinutes} минут"))

        val cmdTv = TextView(this).apply {
            text = preview.command
            setTextColor(Color.parseColor("#60A5FA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(13.5f))
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(6), 0, 0)
        }
        infoBox.addView(cmdTv)
        body.addView(infoBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })

        body.addView(menuButton("ПОДТВЕРДИТЬ", "#16A34A") {
            val pending = PunishmentManager.toPendingCommand(preview, currentTarget?.reportId)
            AdminToolsHub.commandManager.queuePunishmentCommand(pending)
            AdminToolsHub.commandManager.copyCommandToClipboard(this, preview.command, showToast = true)
            AdminToolsHub.recordAdminAction(
                reportId = currentTarget?.reportId,
                playerNick = preview.playerNick,
                playerId = preview.playerId,
                title = "Наказание ${preview.template.code}",
                command = preview.command
            )
            currentTarget?.reportId?.let { rid ->
                AdminToolsHub.markReportStatus(rid, ReportStatus.CLOSED, preview.command)
            }
            activePreview = null
            currentMode = PanelViewMode.COLLAPSED
            renderOverlay()
        })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(
            menuButton("ИЗМЕНИТЬ", "#1E293B") {
                currentMode = PanelViewMode.PUNISH_TIME
                renderOverlay()
            },
            LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(6) }
        )
        row.addView(
            menuButton("ОТМЕНИТЬ", "#311419", "#FCA5A5") {
                activePreview = null
                currentMode = PanelViewMode.MENU
                renderOverlay()
            },
            LinearLayout.LayoutParams(0, dp(40), 1f)
        )
        body.addView(row)

        return outer
    }

    private fun buildQuickPunishCard(lp: WindowManager.LayoutParams): View {
        val target = currentTarget
        if (target == null) {
            currentMode = PanelViewMode.SELECT_PLAYER
            return buildPlayerPickerCard(lp)
        }
        val (outer, body) = cardShell("Быстрые наказания", lp, showBack = true)
        body.addView(targetBanner())

        val quickList = currentTemplates.filter { it.isQuick }.ifEmpty { currentTemplates.take(5) }
        quickList.forEach { tpl ->
            body.addView(menuButton("${tpl.code} • ${tpl.defaultMinutes}м — /jail", "#1A253B") {
                selectedTemplate = tpl
                selectedDuration = tpl.defaultMinutes
                activePreview = PunishmentManager.buildPreview(target, tpl, tpl.defaultMinutes)
                currentMode = PanelViewMode.PUNISH_PREVIEW
                renderOverlay()
            })
        }
        return outer
    }

    private fun buildPlayerPickerCard(lp: WindowManager.LayoutParams): View {
        val (outer, body) = cardShell("Выбрать игрока", lp, showBack = true)
        body.addView(targetBanner())

        val input = EditText(this).apply {
            hint = "Введите ID игрока вручную"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.parseColor("#F1F5F9"))
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(currentTarget?.playerId?.toString().orEmpty())
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B1120"))
                setStroke(dp(1), Color.parseColor("#334155"))
                cornerRadius = dp(10).toFloat()
            }
        }
        body.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42)).apply {
            bottomMargin = dp(8)
        })

        body.addView(menuButton("Применить ID", "#2563EB") {
            val id = input.text.toString().trim().toIntOrNull()
            if (id != null && id in 0..99999) {
                AdminToolsHub.setManualTargetPlayer(id)
                currentMode = PanelViewMode.MENU
                renderOverlay()
            } else {
                Toast.makeText(this, "Некорректный ID", Toast.LENGTH_SHORT).show()
            }
        })

        val recent = AdminToolsHub.activeReports.value.takeLast(4).reversed()
        if (recent.isNotEmpty()) {
            body.addView(mutedNote("Из последних репортов:"))
            recent.forEach { report ->
                body.addView(menuButton("${report.nickName} [${report.playerId}]", "#1A253B") {
                    AdminToolsHub.selectTargetFromReport(report)
                    currentMode = PanelViewMode.MENU
                    renderOverlay()
                })
            }
        }
        return outer
    }

    private fun targetBanner(): View {
        val target = currentTarget
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B1120"))
                setStroke(dp(1), if (target != null) Color.parseColor("#1D4ED8") else Color.parseColor("#334155"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }

            addView(TextView(context).apply {
                text = if (target != null) "Игрок: ${target.nickName} [${target.playerId}]" else "Игрок не выбран"
                setTextColor(if (target != null) Color.parseColor("#60A5FA") else Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(12f))
                setTypeface(Typeface.DEFAULT_BOLD)
            })
            if (!target?.messagePreview.isNullOrBlank()) {
                addView(TextView(context).apply {
                    text = target!!.messagePreview
                    maxLines = 1
                    setTextColor(Color.parseColor("#94A3B8"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(10.5f))
                })
            }
        }
    }

    private fun menuButton(
        label: String,
        bgHex: String,
        textHex: String = "#F1F5F9",
        onClick: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.parseColor(textHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(12f))
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(40)
            ).apply { bottomMargin = dp(6) }
            setOnClickListener { onClick() }
        }
    }

    private fun miniHeaderBtn(
        label: String,
        bgHex: String = "#1E293B",
        textHex: String = "#E2E8F0",
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.parseColor(textHex))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(13f))
        setPadding(0, 0, 0, 0)
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(8).toFloat()
        }
        setOnClickListener { onClick() }
    }

    private fun previewLine(textStr: String): TextView = TextView(this).apply {
        text = textStr
        setTextColor(Color.parseColor("#E2E8F0"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(11.5f))
        setPadding(0, dp(1), 0, dp(1))
    }

    private fun mutedNote(textStr: String): TextView = TextView(this).apply {
        text = textStr
        setTextColor(Color.parseColor("#94A3B8"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(11f))
        setPadding(0, dp(4), 0, dp(4))
    }

    override fun onDestroy() {
        removeOverlay()
        scope.cancel()
        AdminToolsHub.updateServiceStatus { it.copy(floatingPanelRunning = false) }
        super.onDestroy()
    }
}
