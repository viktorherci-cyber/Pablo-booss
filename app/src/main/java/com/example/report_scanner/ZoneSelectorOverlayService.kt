package com.example.report_scanner

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.core.AdminToolsHub
import com.example.core.ScanZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Full-screen interactive overlay allowing the administrator to position and resize
 * the exact report scan zone directly over Grand Mobile RP, then save X/Y/W/H,
 * screen resolution, and UI density scale.
 */
class ZoneSelectorOverlayService : Service() {

    companion object {
        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            context.startService(Intent(context, ZoneSelectorOverlayService::class.java))
            return true
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ZoneSelectorOverlayService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var windowManager: WindowManager
    private var rootView: View? = null

    private var zoneX = 40
    private var zoneY = 220
    private var zoneW = 640
    private var zoneH = 300
    private var screenW = 1080
    private var screenH = 2400
    private var densityScale = 2f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AdminToolsHub.init(applicationContext)
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Предоставьте разрешение поверх других приложений", Toast.LENGTH_SHORT).show()
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = ScreenMetricsHelper.getCurrentMetrics(this)
        screenW = metrics.widthPx
        screenH = metrics.heightPx
        densityScale = metrics.densityScale

        val initialZone = AdminToolsHub.settings.value.scanZone
            ?: ScanZone.defaultForScreen(screenW, screenH, densityScale)
        val rect = initialZone.toRectForScreen(screenW, screenH)
        zoneX = rect.left
        zoneY = rect.top
        zoneW = rect.width().coerceAtLeast(dp(120))
        zoneH = rect.height().coerceAtLeast(dp(80))

        showOverlay()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlay() {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#66090D16"))
        }

        // Draggable rectangular scan frame
        val frameView = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#223B82F6"))
                setStroke(dp(2), Color.parseColor("#60A5FA"))
                cornerRadius = dp(10).toFloat()
            }
        }

        val infoLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#D90F172A"))
                cornerRadius = dp(6).toFloat()
            }
            text = formatCoordsText()
        }
        frameView.addView(
            infoLabel,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ).apply { setMargins(dp(8), dp(8), dp(8), dp(8)) }
        )

        // Resize handle (bottom-right corner)
        val resizeHandle = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#3B82F6"))
                setStroke(dp(2), Color.parseColor("#E0F2FE"))
                cornerRadius = dp(8).toFloat()
            }
            contentDescription = "Изменить размер зоны"
        }
        frameView.addView(
            resizeHandle,
            FrameLayout.LayoutParams(dp(34), dp(34), Gravity.BOTTOM or Gravity.END)
                .apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }
        )

        val frameLp = FrameLayout.LayoutParams(zoneW, zoneH, Gravity.TOP or Gravity.START).apply {
            leftMargin = zoneX
            topMargin = zoneY
        }
        root.addView(frameView, frameLp)

        // Move gesture on frame body
        var dragStartX = 0f
        var dragStartY = 0f
        var origX = 0
        var origY = 0
        frameView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartX = event.rawX
                    dragStartY = event.rawY
                    origX = zoneX
                    origY = zoneY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - dragStartX).toInt()
                    val dy = (event.rawY - dragStartY).toInt()
                    zoneX = (origX + dx).coerceIn(0, (screenW - zoneW).coerceAtLeast(0))
                    zoneY = (origY + dy).coerceIn(0, (screenH - zoneH).coerceAtLeast(0))
                    frameLp.leftMargin = zoneX
                    frameLp.topMargin = zoneY
                    frameView.layoutParams = frameLp
                    infoLabel.text = formatCoordsText()
                    true
                }
                else -> false
            }
        }

        // Resize gesture on bottom-right handle
        var rStartX = 0f
        var rStartY = 0f
        var origW = 0
        var origH = 0
        resizeHandle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    rStartX = event.rawX
                    rStartY = event.rawY
                    origW = zoneW
                    origH = zoneH
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - rStartX).toInt()
                    val dy = (event.rawY - rStartY).toInt()
                    zoneW = (origW + dx).coerceIn(dp(110), (screenW - zoneX).coerceAtLeast(dp(110)))
                    zoneH = (origH + dy).coerceIn(dp(70), (screenH - zoneY).coerceAtLeast(dp(70)))
                    frameLp.width = zoneW
                    frameLp.height = zoneH
                    frameView.layoutParams = frameLp
                    infoLabel.text = formatCoordsText()
                    true
                }
                else -> false
            }
        }

        // Bottom control bar with Cancel & Save Zone buttons
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EC101622"))
                setStroke(dp(1), Color.parseColor("#26324A"))
                cornerRadius = dp(16).toFloat()
            }
        }

        val hintText = TextView(this).apply {
            text = "Перетащите рамку и потяните угол"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, dp(12), 0)
        }

        val cancelBtn = Button(this).apply {
            text = "Отмена"
            setTextColor(Color.parseColor("#E2E8F0"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener { stopSelf() }
        }

        val saveBtn = Button(this).apply {
            text = "Сохранить зону"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2563EB"))
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener {
                val saved = ScanZone(
                    x = zoneX,
                    y = zoneY,
                    width = zoneW,
                    height = zoneH,
                    screenWidth = screenW,
                    screenHeight = screenH,
                    densityScale = densityScale,
                    isConfigured = true
                )
                scope.launch {
                    AdminToolsHub.settingsStore.saveScanZone(saved)
                    Toast.makeText(
                        this@ZoneSelectorOverlayService,
                        "Зона сохранена: ${zoneW}x${zoneH} (${zoneX}, ${zoneY})",
                        Toast.LENGTH_SHORT
                    ).show()
                    stopSelf()
                }
            }
        }

        val topHintBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6101622"))
                cornerRadius = dp(12).toFloat()
            }
            addView(hintText)
        }
        root.addView(
            topHintBar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply { setMargins(dp(16), dp(40), dp(16), 0) }
        )

        bar.addView(cancelBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply {
            marginEnd = dp(10)
        })
        bar.addView(saveBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)))

        root.addView(
            bar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply { setMargins(dp(16), 0, dp(16), dp(42)) }
        )

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        rootView = root
        windowManager.addView(root, lp)
    }

    private fun formatCoordsText(): String =
        "ЗОНА  X:$zoneX  Y:$zoneY  ${zoneW}×${zoneH}"

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    override fun onDestroy() {
        rootView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        rootView = null
        scope.cancel()
        super.onDestroy()
    }
}
