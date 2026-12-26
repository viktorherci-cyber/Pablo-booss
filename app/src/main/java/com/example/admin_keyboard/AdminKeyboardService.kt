package com.example.admin_keyboard

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.core.AdminSettings
import com.example.core.AdminToolsHub
import com.example.core.KeyboardThemeMode
import com.example.core.PendingCommand
import com.example.core.ReportData
import com.example.core.ReportStatus
import com.example.database.QuickReplyEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Custom dark Android InputMethodService (ADMIN KEYBOARD).
 * Displays live sorted ReportData cards with FOLLOW/ANSWER/SKIP actions,
 * safe two-step /ans -> /sp confirmation flow, quick replies strip,
 * pending command bar, and dark RU/EN keypad.
 */
class AdminKeyboardService : InputMethodService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var rootContainer: LinearLayout? = null
    private var reportStripContainer: LinearLayout? = null
    private var pendingBarContainer: LinearLayout? = null
    private var quickReplyStrip: LinearLayout? = null
    private var keyGridContainer: LinearLayout? = null

    private var isRussian = true
    private var isShifted = false
    private var showSymbols = false
    private var activeReports: List<ReportData> = emptyList()
    private var quickReplies: List<QuickReplyEntity> = emptyList()
    private var pendingCommand: PendingCommand? = null
    private var followUpSp: PendingCommand? = null
    private var settings: AdminSettings = AdminSettings()
    private var selectedReplyReport: ReportData? = null
    private var isPasswordField = false

    override fun onCreate() {
        super.onCreate()
        AdminToolsHub.init(applicationContext)
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(6), dp(4), dp(10))
            setBackgroundColor(bgColor())
        }
        rootContainer = root

        // 1. Live Report Queue / Pending Command banner
        pendingBarContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(pendingBarContainer)

        reportStripContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(reportStripContainer)

        // 2. Quick replies horizontal strip
        val qrScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        quickReplyStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(2), dp(4), dp(2), dp(4))
        }
        qrScroll.addView(quickReplyStrip)
        root.addView(qrScroll)

        // 3. Keyboard keys container
        keyGridContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(keyGridContainer)

        observeHub()
        rebuildAllSections()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        isPasswordField = isSensitiveField(info)

        // If a /sp follow-up was queued after /ans, gently offer it when chat re-opens!
        if (!isPasswordField &&
            AdminToolsHub.commandManager.pendingCommand.value == null &&
            AdminToolsHub.commandManager.followUpSpCommand.value != null
        ) {
            AdminToolsHub.commandManager.promoteFollowUpToPending()
        }

        rebuildAllSections()
    }

    private fun observeHub() {
        scope.launch {
            combine(
                AdminToolsHub.activeReports,
                AdminToolsHub.quickReplies,
                AdminToolsHub.commandManager.pendingCommand,
                AdminToolsHub.commandManager.followUpSpCommand,
                AdminToolsHub.settings
            ) { reports, replies, pending, followUp, s ->
                Tuple5(reports, replies, pending, followUp, s)
            }.collect { (reports, replies, pending, followUp, s) ->
                activeReports = reports.sortedBy { it.detectedAt }
                quickReplies = replies
                pendingCommand = pending
                followUpSp = followUp
                settings = s
                rootContainer?.setBackgroundColor(bgColor())
                rebuildAllSections()
            }
        }
    }

    private data class Tuple5<A, B, C, D, E>(
        val a: A,
        val b: B,
        val c: C,
        val d: D,
        val e: E
    )

    private fun isSensitiveField(info: EditorInfo?): Boolean {
        val type = info?.inputType ?: return false
        val variation = type and InputType.TYPE_MASK_VARIATION
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
    }

    private fun rebuildAllSections() {
        buildPendingBar()
        buildReportsStrip()
        buildQuickRepliesBar()
        buildKeysGrid()
    }

    private fun buildPendingBar() {
        val container = pendingBarContainer ?: return
        container.removeAllViews()
        val cmd = pendingCommand ?: return
        if (isPasswordField) return

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#142547"))
                setStroke(dp(1), Color.parseColor("#3B82F6"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(2), 0, dp(2), dp(6)) }
        }

        val top = TextView(this).apply {
            text = "Подтвердите вставку (${cmd.type.labelRu}):"
            setTextColor(Color.parseColor("#93C5FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        val commandText = TextView(this).apply {
            text = cmd.command
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(2), 0, dp(5))
        }
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        val insertBtn = smallActionBtn("ВСТАВИТЬ", "#2563EB") {
            val ic = currentInputConnection
            if (ic != null && !isPasswordField) {
                ic.commitText(cmd.command, 1)
                AdminToolsHub.recordAdminAction(
                    reportId = cmd.reportId,
                    playerNick = cmd.playerNick,
                    playerId = cmd.playerId,
                    title = cmd.type.labelRu,
                    command = cmd.command
                )
                cmd.reportId?.let { rid ->
                    val nextStatus = when {
                        cmd.command.startsWith("/sp") -> ReportStatus.FOLLOWING
                        cmd.command.startsWith("/ans") -> ReportStatus.ANSWERED
                        else -> ReportStatus.CLOSED
                    }
                    AdminToolsHub.markReportStatus(rid, nextStatus, cmd.command)
                }
                AdminToolsHub.commandManager.clearPending()
                if (cmd.followUpCommand != null) {
                    Toast.makeText(
                        this,
                        "Отправьте /ans. После повторного открытия чата предложим ${cmd.followUpCommand}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } else {
                AdminToolsHub.commandManager.copyCommandToClipboard(this, cmd.command, true)
            }
        }
        val copyBtn = smallActionBtn("КОПИРОВАТЬ", "#1E293B") {
            AdminToolsHub.commandManager.copyCommandToClipboard(this, cmd.command, true)
        }
        val cancelBtn = smallActionBtn("ОТМЕНА", "#311419", "#FCA5A5") {
            AdminToolsHub.commandManager.clearPending()
        }

        btnRow.addView(insertBtn, LinearLayout.LayoutParams(0, dp(34), 1.2f).apply { marginEnd = dp(4) })
        btnRow.addView(copyBtn, LinearLayout.LayoutParams(0, dp(34), 1.1f).apply { marginEnd = dp(4) })
        btnRow.addView(cancelBtn, LinearLayout.LayoutParams(0, dp(34), 0.9f))

        card.addView(top)
        card.addView(commandText)
        card.addView(btnRow)
        container.addView(card)
    }

    private fun buildReportsStrip() {
        val container = reportStripContainer ?: return
        container.removeAllViews()
        if (!settings.keyboardShowReports || isPasswordField) return
        if (activeReports.isEmpty()) return

        // Compact horizontal scrollable list of pending reports sorted by detection time
        val hScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        activeReports.take(6).forEach { report ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(7), dp(10), dp(7))
                background = GradientDrawable().apply {
                    setColor(cardColor())
                    setStroke(dp(1), if (selectedReplyReport?.reportId == report.reportId) Color.parseColor("#3B82F6") else Color.parseColor("#26324A"))
                    cornerRadius = dp(10).toFloat()
                }
            }

            val title = TextView(this).apply {
                text = "${report.nickName} [${report.playerId}]"
                setTextColor(Color.parseColor("#60A5FA"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(Typeface.DEFAULT_BOLD)
                maxLines = 1
            }
            val msg = TextView(this).apply {
                text = report.messageText
                setTextColor(Color.parseColor("#E2E8F0"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                maxLines = 1
                setPadding(0, dp(1), 0, dp(5))
            }

            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            actions.addView(
                smallActionBtn("СЛЕДИТЬ", "#2563EB") {
                    AdminToolsHub.selectTargetFromReport(report)
                    AdminToolsHub.commandManager.queueFollowFlow(
                        report = report,
                        answerTemplate = settings.activeFollowAnswerTemplate
                    )
                    AdminToolsHub.markReportStatus(report.reportId, ReportStatus.FOLLOWING, "Выбран для слежки")
                    rebuildAllSections()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)).apply { marginEnd = dp(4) }
            )
            actions.addView(
                smallActionBtn("ОТВЕТИТЬ", "#1E293B") {
                    AdminToolsHub.selectTargetFromReport(report)
                    selectedReplyReport = report
                    val cmd = AdminToolsHub.commandManager.buildAnswerCommand(report.playerId, "")
                    AdminToolsHub.commandManager.queueCustomOrQuickCommand(
                        rawCommand = "$cmd ",
                        playerNick = report.nickName,
                        playerId = report.playerId,
                        reportId = report.reportId,
                        type = com.example.core.CommandType.ANSWER,
                        description = "Выберите быстрый ответ ниже"
                    )
                    rebuildAllSections()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)).apply { marginEnd = dp(4) }
            )
            actions.addView(
                smallActionBtn("ПРОПУСТИТЬ", "#1E293B", "#94A3B8") {
                    AdminToolsHub.dismissReport(report.reportId)
                    if (selectedReplyReport?.reportId == report.reportId) selectedReplyReport = null
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30))
            )

            card.addView(title)
            card.addView(msg)
            card.addView(actions)

            row.addView(
                card,
                LinearLayout.LayoutParams(dp(258), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6)
                    bottomMargin = dp(4)
                }
            )
        }
        hScroll.addView(row)
        container.addView(hScroll)
    }

    private fun buildQuickRepliesBar() {
        val strip = quickReplyStrip ?: return
        strip.removeAllViews()
        if (!settings.keyboardShowQuickReplies || isPasswordField) return

        // Always include quick / slash prefix chip
        strip.addView(replyChip("/") { currentInputConnection?.commitText("/", 1) })

        val targetId = selectedReplyReport?.playerId ?: AdminToolsHub.targetPlayer.value?.playerId
        quickReplies.forEach { reply ->
            strip.addView(replyChip(reply.title) {
                val resolved = if (reply.isCommand) {
                    AdminToolsHub.commandManager.resolvePlaceholders(reply.text, targetId, null)
                } else if (selectedReplyReport != null) {
                    AdminToolsHub.commandManager.buildAnswerCommand(selectedReplyReport!!.playerId, reply.text)
                } else {
                    reply.text
                }
                AdminToolsHub.commandManager.queueCustomOrQuickCommand(
                    rawCommand = resolved,
                    playerNick = selectedReplyReport?.nickName ?: AdminToolsHub.targetPlayer.value?.nickName,
                    playerId = targetId,
                    reportId = selectedReplyReport?.reportId,
                    type = if (reply.isCommand) com.example.core.CommandType.CUSTOM else com.example.core.CommandType.ANSWER,
                    description = reply.title
                )
            })
        }
    }

    private fun buildKeysGrid() {
        val grid = keyGridContainer ?: return
        grid.removeAllViews()

        val rows: List<List<String>> = when {
            showSymbols -> listOf(
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                listOf("/", "[", "]", ":", "-", "_", "(", ")", "@", "!"),
                listOf("?", ".", ",", "\"", "'", "+", "=", "%", "*", "⌫")
            )
            isRussian -> listOf(
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                listOf("й", "ц", "у", "к", "е", "н", "г", "ш", "щ", "з", "х"),
                listOf("ф", "ы", "в", "а", "п", "р", "о", "л", "д", "ж", "э"),
                listOf("⇧", "я", "ч", "с", "м", "и", "т", "ь", "б", "ю", "⌫")
            )
            else -> listOf(
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                listOf("⇧", "z", "x", "c", "v", "b", "n", "m", "⌫")
            )
        }

        val keyH = ((settings.keyboardHeightDp - 78) / (rows.size + 1)).coerceIn(38, 56)

        rows.forEach { keys ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            keys.forEach { key ->
                val weight = if (key == "⇧" || key == "⌫") 1.45f else 1f
                val display = when {
                    key == "⇧" || key == "⌫" -> key
                    isShifted -> key.uppercase()
                    else -> key
                }
                val btn = Button(this).apply {
                    text = display
                    isAllCaps = false
                    setPadding(0, 0, 0, 0)
                    setTextColor(Color.parseColor("#F1F5F9"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (key.length == 1 && key[0].isDigit()) 14f else 15.5f)
                    background = GradientDrawable().apply {
                        setColor(if (key == "⇧" || key == "⌫") specialKeyColor() else keyColor())
                        cornerRadius = dp(7).toFloat()
                    }
                    setOnClickListener { handleKeyPress(key) }
                }
                rowLayout.addView(btn, LinearLayout.LayoutParams(0, dp(keyH), weight).apply {
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                })
            }
            grid.addView(rowLayout)
        }

        // Bottom space row
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        bottomRow.addView(bottomKey(if (showSymbols) "АБВ" else "?123", 1.3f, keyH, true) {
            showSymbols = !showSymbols
            rebuildAllSections()
        })
        bottomRow.addView(bottomKey(if (isRussian) "RU" else "EN", 1.0f, keyH, true) {
            isRussian = !isRussian
            showSymbols = false
            rebuildAllSections()
        })
        bottomRow.addView(bottomKey("⌨", 0.9f, keyH, true) {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        })
        bottomRow.addView(bottomKey("Пробел", 3.6f, keyH, false) {
            currentInputConnection?.commitText(" ", 1)
        })
        bottomRow.addView(bottomKey(".", 0.8f, keyH, true) {
            currentInputConnection?.commitText(".", 1)
        })
        bottomRow.addView(bottomKey("↵", 1.4f, keyH, true, accent = true) {
            val ic = currentInputConnection
            if (ic != null) {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        })
        grid.addView(bottomRow)
    }

    private fun handleKeyPress(key: String) {
        val ic = currentInputConnection ?: return
        when (key) {
            "⌫" -> ic.deleteSurroundingText(1, 0)
            "⇧" -> {
                isShifted = !isShifted
                buildKeysGrid()
            }
            else -> {
                val out = if (isShifted) key.uppercase() else key
                ic.commitText(out, 1)
                if (isShifted) {
                    isShifted = false
                    buildKeysGrid()
                }
            }
        }
    }

    private fun replyChip(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.parseColor("#E2E8F0"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        setPadding(dp(10), dp(2), dp(10), dp(2))
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#182338"))
            setStroke(dp(1), Color.parseColor("#2B3B59"))
            cornerRadius = dp(14).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp(32)
        ).apply { marginEnd = dp(5) }
        setOnClickListener { onClick() }
    }

    private fun smallActionBtn(
        label: String,
        bgHex: String,
        textHex: String = "#FFFFFF",
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.parseColor(textHex))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        setTypeface(Typeface.DEFAULT_BOLD)
        setPadding(dp(8), 0, dp(8), 0)
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(7).toFloat()
        }
        setOnClickListener { onClick() }
    }

    private fun bottomKey(
        label: String,
        weight: Float,
        heightDp: Int,
        special: Boolean,
        accent: Boolean = false,
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setPadding(0, 0, 0, 0)
        setTextColor(Color.parseColor("#F1F5F9"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        background = GradientDrawable().apply {
            setColor(
                when {
                    accent -> Color.parseColor("#2563EB")
                    special -> specialKeyColor()
                    else -> keyColor()
                }
            )
            cornerRadius = dp(7).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(0, dp(heightDp), weight).apply {
            setMargins(dp(2), dp(2), dp(2), dp(2))
        }
        setOnClickListener { onClick() }
    }

    private fun bgColor(): Int = when (settings.keyboardTheme) {
        KeyboardThemeMode.OBSIDIAN -> Color.parseColor("#090D16")
        KeyboardThemeMode.GRAPHITE -> Color.parseColor("#14171D")
        KeyboardThemeMode.BLUE_NIGHT -> Color.parseColor("#0A1326")
    }

    private fun cardColor(): Int = when (settings.keyboardTheme) {
        KeyboardThemeMode.OBSIDIAN -> Color.parseColor("#121927")
        KeyboardThemeMode.GRAPHITE -> Color.parseColor("#1E232B")
        KeyboardThemeMode.BLUE_NIGHT -> Color.parseColor("#11203D")
    }

    private fun keyColor(): Int = when (settings.keyboardTheme) {
        KeyboardThemeMode.OBSIDIAN -> Color.parseColor("#1A2233")
        KeyboardThemeMode.GRAPHITE -> Color.parseColor("#252B36")
        KeyboardThemeMode.BLUE_NIGHT -> Color.parseColor("#1B2D4E")
    }

    private fun specialKeyColor(): Int = when (settings.keyboardTheme) {
        KeyboardThemeMode.OBSIDIAN -> Color.parseColor("#121927")
        KeyboardThemeMode.GRAPHITE -> Color.parseColor("#1B2029")
        KeyboardThemeMode.BLUE_NIGHT -> Color.parseColor("#12213B")
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
