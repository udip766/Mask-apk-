package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.AegisLockApplication
import com.example.MainActivity
import com.example.R
import com.example.data.repository.VaultRepository
import com.example.security.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AppLockMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repository: VaultRepository

    @Volatile
    private var isForegroundPromoted: Boolean = false

    @Volatile
    private var lockedPackages: Set<String> = emptySet()

    @Volatile
    private var lockedAppNames: Map<String, String> = emptyMap()

    @Volatile
    private var relockTimeoutMillis: Long = 0L

    @Volatile
    private var lastDetectedForegroundPackage: String? = null

    @Volatile
    private var lastLockTriggerTimeMs: Long = 0L

    @Volatile
    private var lastLockTriggerPackage: String? = null

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                repository.clearAllTemporaryUnlocks()
                lastDetectedForegroundPackage = null
                OverlayShieldController.dismiss()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = (application as AegisLockApplication).vaultRepository
        createNotificationChannel()
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        _isRunning.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            OverlayShieldController.dismiss()
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(lockedPackages.size)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!isForegroundPromoted) {
            isForegroundPromoted = true
            startObserversAndMonitor()
        }

        return START_STICKY
    }

    private fun startObserversAndMonitor() {
        serviceScope.launch {
            repository.lockedAppsFlow.collect { list ->
                lockedPackages = list.map { it.packageName }.toSet()
                lockedAppNames = list.associate { it.packageName to it.appName }
                updateNotification(list.size)
            }
        }

        serviceScope.launch {
            repository.settingsFlow.collect { settings ->
                relockTimeoutMillis = settings.relockTimeout.millis
                if (!settings.protectionEnabled) {
                    OverlayShieldController.dismiss()
                    stopSelf()
                }
            }
        }

        serviceScope.launch {
            monitorForegroundAppsLoop()
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        OverlayShieldController.dismiss()
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: Exception) {
            // Already unregistered
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun monitorForegroundAppsLoop() {
        val usageStatsManager =
            getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

        while (serviceScope.isActive) {
            if (usageStatsManager != null &&
                lockedPackages.isNotEmpty() &&
                PermissionHelper.hasUsageStatsPermission(this)
            ) {
                val foregroundPkg = detectTopForegroundPackage(usageStatsManager)
                if (!foregroundPkg.isNullOrBlank()) {
                    handleForegroundPackage(foregroundPkg)
                }
            }
            delay(POLL_INTERVAL_MS)
        }
    }

    private fun detectTopForegroundPackage(usageStatsManager: UsageStatsManager): String? {
        val endTime = System.currentTimeMillis()
        val beginTime = endTime - EVENT_LOOKBACK_MS

        val events = try {
            usageStatsManager.queryEvents(beginTime, endTime)
        } catch (_: SecurityException) {
            return null
        }

        var latestPackage: String? = null
        var latestTimestamp = 0L

        if (events != null) {
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                @Suppress("DEPRECATION")
                val isForegroundEvent = event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        event.eventType == UsageEvents.Event.ACTIVITY_RESUMED)

                val pkg = event.packageName
                if (isForegroundEvent &&
                    !pkg.isNullOrBlank() &&
                    !isTransientSystemOverlay(pkg) &&
                    event.timeStamp >= latestTimestamp
                ) {
                    latestTimestamp = event.timeStamp
                    latestPackage = pkg
                }
            }
        }

        if (latestPackage != null) {
            return latestPackage
        }

        // Fallback for OEMs (including OPPO ColorOS) that occasionally batch or clear UsageEvents
        val stats = try {
            usageStatsManager.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                endTime - 60_000L,
                endTime
            )
        } catch (_: Exception) {
            null
        }

        val mostRecent = stats
            ?.filter { !it.packageName.isNullOrBlank() && !isTransientSystemOverlay(it.packageName) }
            ?.maxByOrNull { it.lastTimeUsed }

        if (mostRecent != null && (endTime - mostRecent.lastTimeUsed) <= 8_000L) {
            return mostRecent.packageName
        }

        return lastDetectedForegroundPackage
    }

    private fun isTransientSystemOverlay(pkg: String): Boolean {
        return pkg == "com.android.systemui" ||
            pkg == "android" ||
            pkg.contains("inputmethod") ||
            pkg.contains("keyboard") ||
            pkg.startsWith("com.coloros.floatassistant") ||
            pkg.startsWith("com.oplus.gesture") ||
            pkg.startsWith("com.oplus.exsystemservice")
    }

    private fun handleForegroundPackage(pkg: String) {
        if (pkg == packageName) return

        if (pkg != lastDetectedForegroundPackage) {
            repository.onForegroundAppChanged(pkg, packageName)
            lastDetectedForegroundPackage = pkg
            if (OverlayShieldController.currentPackage != null &&
                OverlayShieldController.currentPackage != pkg
            ) {
                OverlayShieldController.dismiss()
            }
        }

        if (pkg in lockedPackages &&
            !repository.isTemporarilyUnlocked(pkg, relockTimeoutMillis, pkg) &&
            !LockOverlayActivity.isForegroundVisible
        ) {
            val now = System.currentTimeMillis()
            val recentlyTriggered = pkg == lastLockTriggerPackage &&
                (now - lastLockTriggerTimeMs) < 1_200L
            if (recentlyTriggered) return

            lastLockTriggerPackage = pkg
            lastLockTriggerTimeMs = now

            val appName = lockedAppNames[pkg] ?: repository.getAppLabelAndIcon(pkg).first
            triggerLockChallenge(pkg, appName)
        }
    }

    private fun triggerLockChallenge(targetPackage: String, targetAppName: String) {
        // 1. Launch LockOverlayActivity (using PendingIntent + direct startActivity fallback)
        LockOverlayActivity.launchFromService(
            context = this,
            targetPackage = targetPackage,
            targetAppName = targetAppName
        )

        // 2. OEM resilience (OPPO ColorOS / Realme / Xiaomi): if ColorOS blocks background
        // startActivity, pop our real WindowManager TYPE_APPLICATION_OVERLAY shield immediately.
        serviceScope.launch {
            delay(380L)
            if (!LockOverlayActivity.isForegroundVisible &&
                !repository.isTemporarilyUnlocked(targetPackage, relockTimeoutMillis, targetPackage) &&
                lastDetectedForegroundPackage == targetPackage
            ) {
                OverlayShieldController.show(
                    context = this@AppLockMonitorService,
                    targetPackage = targetPackage,
                    targetAppName = targetAppName
                )
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(lockedCount: Int) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.notify(NOTIFICATION_ID, buildNotification(lockedCount))
        } catch (_: Exception) {
            // Ignore notification update errors if notifications are revoked
        }
    }

    private fun buildNotification(lockedCount: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text_template, lockedCount))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "mask_app_monitor_channel"
        private const val NOTIFICATION_ID = 4102
        private const val POLL_INTERVAL_MS = 350L
        private const val EVENT_LOOKBACK_MS = 15_000L
        private const val ACTION_STOP = "com.example.action.STOP_MONITOR"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context): Boolean {
            return try {
                val intent = Intent(context, AppLockMonitorService::class.java)
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun stop(context: Context) {
            OverlayShieldController.dismiss()
            val intent = Intent(context, AppLockMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            context.stopService(intent)
        }
    }
}
