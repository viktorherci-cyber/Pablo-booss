package com.example

import android.app.Application
import com.example.core.AdminToolsHub
import com.example.report_scanner.NotificationHelper

class AdminToolsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        AdminToolsHub.init(this)
    }
}
