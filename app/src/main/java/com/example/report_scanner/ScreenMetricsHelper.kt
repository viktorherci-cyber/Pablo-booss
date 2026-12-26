package com.example.report_scanner

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager

data class ScreenMetrics(
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val densityScale: Float
)

object ScreenMetricsHelper {
    fun getCurrentMetrics(context: Context): ScreenMetrics {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val resMetrics = context.resources.displayMetrics
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            ScreenMetrics(
                widthPx = bounds.width().coerceAtLeast(1),
                heightPx = bounds.height().coerceAtLeast(1),
                densityDpi = resMetrics.densityDpi,
                densityScale = resMetrics.density
            )
        } else {
            @Suppress("DEPRECATION")
            val dm = DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }
            ScreenMetrics(
                widthPx = dm.widthPixels.coerceAtLeast(1),
                heightPx = dm.heightPixels.coerceAtLeast(1),
                densityDpi = dm.densityDpi,
                densityScale = dm.density
            )
        }
    }
}
