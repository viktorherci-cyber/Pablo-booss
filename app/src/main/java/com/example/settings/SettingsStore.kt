package com.example.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.AdminSettings
import com.example.core.KeyboardThemeMode
import com.example.core.PatternConfig
import com.example.core.ScanZone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.adminDataStore: DataStore<Preferences> by preferencesDataStore(name = "admin_tools_prefs")

class SettingsStore(private val context: Context) {

    private object Keys {
        val ZONE_CONFIGURED = booleanPreferencesKey("zone_configured")
        val ZONE_X = intPreferencesKey("zone_x")
        val ZONE_Y = intPreferencesKey("zone_y")
        val ZONE_W = intPreferencesKey("zone_w")
        val ZONE_H = intPreferencesKey("zone_h")
        val ZONE_SCREEN_W = intPreferencesKey("zone_screen_w")
        val ZONE_SCREEN_H = intPreferencesKey("zone_screen_h")
        val ZONE_DENSITY = floatPreferencesKey("zone_density")

        val SCANNER_ENABLED = booleanPreferencesKey("scanner_enabled")
        val OCR_ENABLED = booleanPreferencesKey("ocr_enabled")
        val SCAN_INTERVAL_MS = longPreferencesKey("scan_interval_ms")
        val DEDUP_ENABLED = booleanPreferencesKey("dedup_enabled")
        val DEDUP_WINDOW_MS = longPreferencesKey("dedup_window_ms")
        val SHOW_ANSWERED = booleanPreferencesKey("show_answered_reports")

        val PAT_REPORT = stringPreferencesKey("pat_report_node")
        val PAT_ADM_CHAT = stringPreferencesKey("pat_adm_chat")
        val PAT_ADM_PREFIX = stringPreferencesKey("pat_adm_prefix")
        val PAT_GAME_LINE = stringPreferencesKey("pat_game_line")
        val PAT_STANDALONE_NUM = stringPreferencesKey("pat_standalone_num")
        val PAT_REPORT_COUNT = stringPreferencesKey("pat_report_count")

        val KB_THEME = stringPreferencesKey("kb_theme")
        val KB_HEIGHT_DP = intPreferencesKey("kb_height_dp")
        val KB_SHOW_REPORTS = booleanPreferencesKey("kb_show_reports")
        val KB_SHOW_REPLIES = booleanPreferencesKey("kb_show_replies")

        val PANEL_ENABLED = booleanPreferencesKey("panel_enabled")
        val PANEL_SIZE = intPreferencesKey("panel_size_percent")
        val PANEL_ALPHA = intPreferencesKey("panel_alpha_percent")
        val PANEL_POS_X = intPreferencesKey("panel_pos_x")
        val PANEL_POS_Y = intPreferencesKey("panel_pos_y")
        val PANEL_COMPACT = booleanPreferencesKey("panel_compact_mode")
        val PANEL_SHOW_PUNISH = booleanPreferencesKey("panel_show_punish")
        val PANEL_SHOW_QUICK = booleanPreferencesKey("panel_show_quick")
        val PANEL_SHOW_PLAYER = booleanPreferencesKey("panel_show_player")
        val PANEL_SHOW_SETTINGS = booleanPreferencesKey("panel_show_settings")

        val FOLLOW_ANSWER_TEMPLATE = stringPreferencesKey("follow_answer_template")
    }

    val settingsFlow: Flow<AdminSettings> = context.adminDataStore.data.map { p ->
        val zone = if (p[Keys.ZONE_CONFIGURED] == true) {
            ScanZone(
                x = p[Keys.ZONE_X] ?: 0,
                y = p[Keys.ZONE_Y] ?: 0,
                width = p[Keys.ZONE_W] ?: 600,
                height = p[Keys.ZONE_H] ?: 400,
                screenWidth = p[Keys.ZONE_SCREEN_W] ?: 1080,
                screenHeight = p[Keys.ZONE_SCREEN_H] ?: 2400,
                densityScale = p[Keys.ZONE_DENSITY] ?: 1f,
                isConfigured = true
            )
        } else {
            null
        }

        val patterns = PatternConfig(
            reportNodePattern = p[Keys.PAT_REPORT] ?: PatternConfig.DEFAULT_REPORT_NODE_PATTERN,
            admChatPattern = p[Keys.PAT_ADM_CHAT] ?: PatternConfig.DEFAULT_ADM_CHAT_PATTERN,
            admPrefixPattern = p[Keys.PAT_ADM_PREFIX] ?: PatternConfig.DEFAULT_ADM_PREFIX_PATTERN,
            gameLinePattern = p[Keys.PAT_GAME_LINE] ?: PatternConfig.DEFAULT_GAME_LINE_PATTERN,
            standaloneNumberPattern = p[Keys.PAT_STANDALONE_NUM] ?: PatternConfig.DEFAULT_STANDALONE_NUMBER_PATTERN,
            reportCountPattern = p[Keys.PAT_REPORT_COUNT] ?: PatternConfig.DEFAULT_REPORT_COUNT_PATTERN
        )

        AdminSettings(
            scanZone = zone,
            scannerEnabled = p[Keys.SCANNER_ENABLED] ?: false,
            ocrEnabled = p[Keys.OCR_ENABLED] ?: true,
            scanIntervalMs = p[Keys.SCAN_INTERVAL_MS] ?: 1200L,
            dedupEnabled = p[Keys.DEDUP_ENABLED] ?: true,
            dedupWindowMs = p[Keys.DEDUP_WINDOW_MS] ?: 30_000L,
            showAnsweredReports = p[Keys.SHOW_ANSWERED] ?: false,
            patterns = patterns,
            keyboardTheme = runCatching {
                KeyboardThemeMode.valueOf(p[Keys.KB_THEME] ?: KeyboardThemeMode.OBSIDIAN.name)
            }.getOrDefault(KeyboardThemeMode.OBSIDIAN),
            keyboardHeightDp = p[Keys.KB_HEIGHT_DP] ?: 280,
            keyboardShowReports = p[Keys.KB_SHOW_REPORTS] ?: true,
            keyboardShowQuickReplies = p[Keys.KB_SHOW_REPLIES] ?: true,
            panelEnabled = p[Keys.PANEL_ENABLED] ?: false,
            panelSizePercent = p[Keys.PANEL_SIZE] ?: 100,
            panelAlphaPercent = p[Keys.PANEL_ALPHA] ?: 94,
            panelPosX = p[Keys.PANEL_POS_X] ?: 24,
            panelPosY = p[Keys.PANEL_POS_Y] ?: 260,
            panelCompactMode = p[Keys.PANEL_COMPACT] ?: false,
            panelShowPunish = p[Keys.PANEL_SHOW_PUNISH] ?: true,
            panelShowQuickPunish = p[Keys.PANEL_SHOW_QUICK] ?: true,
            panelShowPlayerPicker = p[Keys.PANEL_SHOW_PLAYER] ?: true,
            panelShowSettings = p[Keys.PANEL_SHOW_SETTINGS] ?: true,
            activeFollowAnswerTemplate = p[Keys.FOLLOW_ANSWER_TEMPLATE]
                ?: "Доброго времени, администрация работает по вашему обращению."
        )
    }

    suspend fun saveScanZone(zone: ScanZone) {
        context.adminDataStore.edit { p ->
            p[Keys.ZONE_CONFIGURED] = true
            p[Keys.ZONE_X] = zone.x
            p[Keys.ZONE_Y] = zone.y
            p[Keys.ZONE_W] = zone.width
            p[Keys.ZONE_H] = zone.height
            p[Keys.ZONE_SCREEN_W] = zone.screenWidth
            p[Keys.ZONE_SCREEN_H] = zone.screenHeight
            p[Keys.ZONE_DENSITY] = zone.densityScale
        }
    }

    suspend fun resetScanZone() {
        context.adminDataStore.edit { p ->
            p[Keys.ZONE_CONFIGURED] = false
        }
    }

    suspend fun updateScannerSettings(
        enabled: Boolean? = null,
        ocrEnabled: Boolean? = null,
        intervalMs: Long? = null,
        dedupEnabled: Boolean? = null,
        dedupWindowMs: Long? = null,
        showAnswered: Boolean? = null
    ) {
        context.adminDataStore.edit { p ->
            enabled?.let { p[Keys.SCANNER_ENABLED] = it }
            ocrEnabled?.let { p[Keys.OCR_ENABLED] = it }
            intervalMs?.let { p[Keys.SCAN_INTERVAL_MS] = it.coerceIn(400L, 5000L) }
            dedupEnabled?.let { p[Keys.DEDUP_ENABLED] = it }
            dedupWindowMs?.let { p[Keys.DEDUP_WINDOW_MS] = it.coerceIn(5000L, 300_000L) }
            showAnswered?.let { p[Keys.SHOW_ANSWERED] = it }
        }
    }

    suspend fun savePatterns(patterns: PatternConfig) {
        context.adminDataStore.edit { p ->
            p[Keys.PAT_REPORT] = patterns.reportNodePattern
            p[Keys.PAT_ADM_CHAT] = patterns.admChatPattern
            p[Keys.PAT_ADM_PREFIX] = patterns.admPrefixPattern
            p[Keys.PAT_GAME_LINE] = patterns.gameLinePattern
            p[Keys.PAT_STANDALONE_NUM] = patterns.standaloneNumberPattern
            p[Keys.PAT_REPORT_COUNT] = patterns.reportCountPattern
        }
    }

    suspend fun updateKeyboardSettings(
        theme: KeyboardThemeMode? = null,
        heightDp: Int? = null,
        showReports: Boolean? = null,
        showReplies: Boolean? = null,
        followTemplate: String? = null
    ) {
        context.adminDataStore.edit { p ->
            theme?.let { p[Keys.KB_THEME] = it.name }
            heightDp?.let { p[Keys.KB_HEIGHT_DP] = it.coerceIn(220, 380) }
            showReports?.let { p[Keys.KB_SHOW_REPORTS] = it }
            showReplies?.let { p[Keys.KB_SHOW_REPLIES] = it }
            followTemplate?.let { p[Keys.FOLLOW_ANSWER_TEMPLATE] = it }
        }
    }

    suspend fun updatePanelSettings(
        enabled: Boolean? = null,
        sizePercent: Int? = null,
        alphaPercent: Int? = null,
        posX: Int? = null,
        posY: Int? = null,
        compactMode: Boolean? = null,
        showPunish: Boolean? = null,
        showQuick: Boolean? = null,
        showPlayer: Boolean? = null,
        showSettings: Boolean? = null
    ) {
        context.adminDataStore.edit { p ->
            enabled?.let { p[Keys.PANEL_ENABLED] = it }
            sizePercent?.let { p[Keys.PANEL_SIZE] = it.coerceIn(70, 140) }
            alphaPercent?.let { p[Keys.PANEL_ALPHA] = it.coerceIn(40, 100) }
            posX?.let { p[Keys.PANEL_POS_X] = it }
            posY?.let { p[Keys.PANEL_POS_Y] = it }
            compactMode?.let { p[Keys.PANEL_COMPACT] = it }
            showPunish?.let { p[Keys.PANEL_SHOW_PUNISH] = it }
            showQuick?.let { p[Keys.PANEL_SHOW_QUICK] = it }
            showPlayer?.let { p[Keys.PANEL_SHOW_PLAYER] = it }
            showSettings?.let { p[Keys.PANEL_SHOW_SETTINGS] = it }
        }
    }
}
