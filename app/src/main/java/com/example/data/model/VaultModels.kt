package com.example.data.model

import android.graphics.drawable.Drawable

data class InstalledApp(
    val packageName: String,
    val appName: String,
    val category: String,
    val isSystemApp: Boolean,
    val isLocked: Boolean,
    val icon: Drawable?
)

enum class RelockTimeout(val millis: Long, val label: String, val subtitle: String) {
    IMMEDIATE(0L, "Instant", "Re-locks immediately when leaving the app"),
    SECONDS_15(15_000L, "15 sec", "Stay unlocked for 15 seconds after leaving"),
    MINUTE_1(60_000L, "1 min", "Stay unlocked for 1 minute after leaving"),
    MINUTES_5(300_000L, "5 min", "Stay unlocked for 5 minutes after leaving");

    companion object {
        fun fromMillis(millis: Long): RelockTimeout =
            entries.firstOrNull { it.millis == millis } ?: IMMEDIATE
    }
}

data class VaultSettings(
    val isSetupComplete: Boolean = false,
    val pinLength: Int = 4,
    val biometricEnabled: Boolean = true,
    val protectionEnabled: Boolean = false,
    val relockTimeout: RelockTimeout = RelockTimeout.IMMEDIATE,
    val scrambleKeypad: Boolean = false,
    val autoPromptBiometric: Boolean = true,
    val hideLockedNotifications: Boolean = true,
    val appliedVersionCode: Int = 1
)

data class PermissionStatus(
    val hasUsageAccess: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val hasNotificationListenerAccess: Boolean = false,
    val hasUnrestrictedBattery: Boolean = true,
    val isAggressiveOem: Boolean = false
) {
    val allCoreGranted: Boolean
        get() = hasUsageAccess && hasOverlayPermission

    val allRecommendedGranted: Boolean
        get() = hasUsageAccess &&
            hasOverlayPermission &&
            hasNotificationPermission &&
            hasNotificationListenerAccess &&
            hasUnrestrictedBattery
}
