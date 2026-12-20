package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.example.AegisLockApplication
import com.example.MainActivity
import com.example.R
import com.example.data.repository.VaultRepository
import com.example.security.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MaskNotificationListenerService : NotificationListenerService() {

    private val listenerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repository: VaultRepository

    @Volatile
    private var lockedPackages: Set<String> = emptySet()

    @Volatile
    private var lockedAppNames: Map<String, String> = emptyMap()

    @Volatile
    private var hideNotificationsEnabled: Boolean = true

    override fun onCreate() {
        super.onCreate()
        repository = (application as AegisLockApplication).vaultRepository
        HiddenNotificationHelper.ensureChannel(this)

        listenerScope.launch {
            repository.lockedAppsFlow.collect { list ->
                lockedPackages = list.map { it.packageName }.toSet()
                lockedAppNames = list.associate { it.packageName to it.appName }
            }
        }

        listenerScope.launch {
            repository.settingsFlow.collect { settings ->
                hideNotificationsEnabled = settings.hideLockedNotifications
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
    }

    override fun onListenerDisconnected() {
        _isConnected.value = false
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        _isConnected.value = false
        listenerScope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || !hideNotificationsEnabled) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (pkg !in lockedPackages) return

        val notification = sbn.notification ?: return
        val flags = notification.flags
        val isOngoingOrSummary = (flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0 ||
            (flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (isOngoingOrSummary) return

        val extras = notification.extras
        val rawTitle = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val rawText = (extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras?.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()

        val appName = lockedAppNames[pkg] ?: repository.getAppLabelAndIcon(pkg).first

        // Immediately cancel the sensitive notification from status bar & lock screen
        try {
            cancelNotification(sbn.key)
        } catch (_: Exception) {
            // Some system notifications cannot be canceled
        }

        // Save privately inside the locked Mask App vault and show the masked privacy alert
        listenerScope.launch {
            repository.recordMaskedNotification(
                packageName = pkg,
                appName = appName,
                originalTitle = rawTitle.ifBlank { appName },
                originalPreview = rawText.ifBlank { "Private notification content hidden" }
            )
            HiddenNotificationHelper.postMaskedAlert(
                context = this@MaskNotificationListenerService,
                appName = appName,
                sourcePackage = pkg
            )
        }
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}

object HiddenNotificationHelper {
    private const val HIDDEN_CHANNEL_ID = "mask_app_hidden_notifications_channel"
    private const val TEST_NOTIFICATION_ID = 7701

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                HIDDEN_CHANNEL_ID,
                context.getString(R.string.hidden_notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.hidden_notification_channel_desc)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun postMaskedAlert(
        context: Context,
        appName: String,
        sourcePackage: String
    ): Boolean {
        if (!PermissionHelper.hasNotificationPermission(context)) return false
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false

        val openVaultIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            sourcePackage.hashCode(),
            openVaultIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hiddenText = context.getString(R.string.hidden_notification_message)
        val alert = NotificationCompat.Builder(context, HIDDEN_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_notification)
            .setContentTitle(appName)
            .setContentText(hiddenText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(hiddenText))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            val notifId = 5000 + (sourcePackage.hashCode() and 0x0FFF)
            manager.notify(notifId, alert)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun postTestMaskedAlert(context: Context): Boolean {
        if (!PermissionHelper.hasNotificationPermission(context)) return false
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false

        val openVaultIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            TEST_NOTIFICATION_ID,
            openVaultIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hiddenText = context.getString(R.string.hidden_notification_message)
        val alert = NotificationCompat.Builder(context, HIDDEN_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_notification)
            .setContentTitle("Mask App Privacy")
            .setContentText(hiddenText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(hiddenText))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            manager.notify(TEST_NOTIFICATION_ID, alert)
            true
        } catch (_: Exception) {
            false
        }
    }
}
