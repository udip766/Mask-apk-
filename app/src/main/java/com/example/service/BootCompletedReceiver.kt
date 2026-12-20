package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.AegisLockApplication
import com.example.security.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val pendingResult = goAsync()
        val app = context.applicationContext as? AegisLockApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.vaultRepository.getCurrentSettings()
                if (settings.protectionEnabled && PermissionHelper.hasUsageStatsPermission(context)) {
                    AppLockMonitorService.start(context)
                }
            } catch (_: Exception) {
                // Ignore if OS denies background FGS start right after boot
            } finally {
                pendingResult.finish()
            }
        }
    }
}
