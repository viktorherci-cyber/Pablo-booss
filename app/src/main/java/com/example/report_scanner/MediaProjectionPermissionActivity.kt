package com.example.report_scanner

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.example.core.AdminToolsHub

/**
 * Translucent helper Activity strictly used to request Android's mandatory
 * MediaProjection consent dialog and immediately launch ReportScannerService.
 */
class MediaProjectionPermissionActivity : Activity() {

    companion object {
        private const val REQ_PROJECTION = 4401

        fun launch(context: Context) {
            val intent = Intent(context, MediaProjectionPermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mpManager.createScreenCaptureIntent(), REQ_PROJECTION)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PROJECTION) {
            if (resultCode == RESULT_OK && data != null) {
                val svcIntent = Intent(this, ReportScannerService::class.java).apply {
                    action = ReportScannerService.ACTION_START
                    putExtra(ReportScannerService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(ReportScannerService.EXTRA_RESULT_DATA, data)
                }
                ContextCompat.startForegroundService(this, svcIntent)
            } else {
                AdminToolsHub.updateServiceStatus {
                    it.copy(ocrRunning = false, lastError = "Захват экрана отклонён пользователем")
                }
            }
        }
        finish()
    }
}
