package com.example.data.repository

import android.graphics.drawable.Drawable
import com.example.data.local.AuthMethod
import com.example.data.local.LockedAppEntity
import com.example.data.local.MaskedNotificationEntity
import com.example.data.local.SecurityEventEntity
import com.example.data.local.SecurityEventType
import com.example.data.local.VaultDao
import com.example.data.local.VaultPreferences
import com.example.data.model.InstalledApp
import com.example.data.model.RelockTimeout
import com.example.data.model.VaultSettings
import com.example.security.PinHasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.concurrent.ConcurrentHashMap

class VaultRepository(
    private val dao: VaultDao,
    private val preferences: VaultPreferences,
    private val appsLoader: InstalledAppsLoader
) {
    val settingsFlow: Flow<VaultSettings> = preferences.settingsFlow
    val lockedAppsFlow: Flow<List<LockedAppEntity>> = dao.observeLockedApps()
    val securityEventsFlow: Flow<List<SecurityEventEntity>> = dao.observeSecurityEvents()
    val maskedNotificationsFlow: Flow<List<MaskedNotificationEntity>> = dao.observeMaskedNotifications()

    // Tracks packages temporarily unlocked for the current session or relock grace period
    private val temporaryUnlockTimestamps = ConcurrentHashMap<String, Long>()
    @Volatile
    private var lastForegroundUnlockedPackage: String? = null

    suspend fun loadInstalledApps(lockedPackages: Set<String>): List<InstalledApp> {
        return appsLoader.loadLaunchableApps(lockedPackages)
    }

    fun getAppLabelAndIcon(packageName: String): Pair<String, Drawable?> {
        return appsLoader.loadAppLabelAndIcon(packageName)
    }

    suspend fun getLockedPackageNames(): Set<String> {
        return dao.getLockedPackageNames().toSet()
    }

    suspend fun getCurrentSettings(): VaultSettings {
        return preferences.settingsFlow.first()
    }

    suspend fun setupMasterPin(pin: String, enableBiometric: Boolean) {
        val hashed = PinHasher.hashPin(pin)
        preferences.saveMasterPin(
            hashBase64 = hashed.hashBase64,
            saltBase64 = hashed.saltBase64,
            pinLength = pin.length,
            markSetupComplete = true
        )
        preferences.setBiometricEnabled(enableBiometric)
        recordEvent(
            packageName = "mask.vault",
            appName = "Mask App Vault",
            eventType = SecurityEventType.PIN_CHANGED,
            authMethod = if (enableBiometric) AuthMethod.BIOMETRIC else AuthMethod.PIN
        )
    }

    suspend fun updateMasterPin(newPin: String) {
        val hashed = PinHasher.hashPin(newPin)
        preferences.saveMasterPin(
            hashBase64 = hashed.hashBase64,
            saltBase64 = hashed.saltBase64,
            pinLength = newPin.length,
            markSetupComplete = true
        )
        recordEvent(
            packageName = "mask.vault",
            appName = "Mask App Vault",
            eventType = SecurityEventType.PIN_CHANGED,
            authMethod = AuthMethod.PIN
        )
    }

    suspend fun verifyMasterPin(pin: String): Boolean {
        val (hash, salt) = preferences.getPinCredentials()
        return PinHasher.verifyPin(pin, hash, salt)
    }

    suspend fun toggleAppLock(packageName: String, appName: String, lock: Boolean) {
        if (lock) {
            dao.upsertLockedApp(LockedAppEntity(packageName = packageName, appName = appName))
            temporaryUnlockTimestamps.remove(packageName)
            recordEvent(packageName, appName, SecurityEventType.APP_LOCKED, AuthMethod.SYSTEM)
        } else {
            dao.deleteLockedApp(packageName)
            temporaryUnlockTimestamps.remove(packageName)
            recordEvent(packageName, appName, SecurityEventType.APP_UNLOCKED, AuthMethod.SYSTEM)
        }
    }

    suspend fun lockApps(apps: List<InstalledApp>) {
        val entities = apps.map { LockedAppEntity(packageName = it.packageName, appName = it.appName) }
        dao.upsertLockedApps(entities)
        temporaryUnlockTimestamps.clear()
        recordEvent(
            packageName = "aegis.batch",
            appName = "All Apps (${entities.size})",
            eventType = SecurityEventType.APP_LOCKED,
            authMethod = AuthMethod.SYSTEM
        )
    }

    suspend fun unlockAllApps() {
        dao.deleteAllLockedApps()
        temporaryUnlockTimestamps.clear()
        recordEvent(
            packageName = "aegis.batch",
            appName = "All Apps",
            eventType = SecurityEventType.APP_UNLOCKED,
            authMethod = AuthMethod.SYSTEM
        )
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        preferences.setBiometricEnabled(enabled)
    }

    suspend fun setProtectionEnabled(enabled: Boolean) {
        preferences.setProtectionEnabled(enabled)
        recordEvent(
            packageName = "aegis.monitor",
            appName = "Protection Shield",
            eventType = if (enabled) SecurityEventType.PROTECTION_STARTED else SecurityEventType.PROTECTION_STOPPED,
            authMethod = AuthMethod.SYSTEM
        )
    }

    suspend fun setRelockTimeout(timeout: RelockTimeout) {
        preferences.setRelockTimeout(timeout)
    }

    suspend fun setScrambleKeypad(enabled: Boolean) {
        preferences.setScrambleKeypad(enabled)
    }

    suspend fun setAutoPromptBiometric(enabled: Boolean) {
        preferences.setAutoPromptBiometric(enabled)
    }

    suspend fun setHideLockedNotifications(enabled: Boolean) {
        preferences.setHideLockedNotifications(enabled)
    }

    suspend fun markMandatoryUpdateApplied(versionCode: Int, versionName: String) {
        preferences.setAppliedVersionCode(versionCode)
        recordEvent(
            packageName = "mask.update",
            appName = "Mask App v$versionName",
            eventType = SecurityEventType.APP_UPDATED,
            authMethod = AuthMethod.SYSTEM
        )
    }

    suspend fun recordMaskedNotification(
        packageName: String,
        appName: String,
        originalTitle: String,
        originalPreview: String
    ) {
        dao.insertMaskedNotification(
            MaskedNotificationEntity(
                packageName = packageName,
                appName = appName,
                originalTitle = originalTitle,
                originalPreview = originalPreview
            )
        )
        recordEvent(
            packageName = packageName,
            appName = appName,
            eventType = SecurityEventType.NOTIFICATION_HIDDEN,
            authMethod = AuthMethod.SYSTEM
        )
    }

    suspend fun deleteMaskedNotification(id: Long) {
        dao.deleteMaskedNotification(id)
    }

    suspend fun clearMaskedNotifications() {
        dao.clearMaskedNotifications()
    }

    suspend fun recordEvent(
        packageName: String,
        appName: String,
        eventType: String,
        authMethod: String
    ) {
        dao.insertSecurityEvent(
            SecurityEventEntity(
                packageName = packageName,
                appName = appName,
                eventType = eventType,
                authMethod = authMethod
            )
        )
    }

    suspend fun clearSecurityEvents() {
        dao.clearSecurityEvents()
    }

    fun markTemporarilyUnlocked(packageName: String) {
        temporaryUnlockTimestamps[packageName] = System.currentTimeMillis()
        lastForegroundUnlockedPackage = packageName
    }

    fun clearAllTemporaryUnlocks() {
        temporaryUnlockTimestamps.clear()
        lastForegroundUnlockedPackage = null
    }

    fun isTemporarilyUnlocked(packageName: String, timeoutMillis: Long, currentForegroundPackage: String?): Boolean {
        val unlockedAt = temporaryUnlockTimestamps[packageName] ?: return false
        if (timeoutMillis <= 0L) {
            // Instant mode: stays unlocked only while the user stays in this app without switching away.
            return lastForegroundUnlockedPackage == packageName &&
                (currentForegroundPackage == null || currentForegroundPackage == packageName)
        }
        val elapsed = System.currentTimeMillis() - unlockedAt
        if (elapsed <= timeoutMillis) {
            return true
        }
        temporaryUnlockTimestamps.remove(packageName)
        return false
    }

    fun onForegroundAppChanged(newPackageName: String, ownPackageName: String) {
        val previous = lastForegroundUnlockedPackage ?: return
        if (newPackageName != previous && newPackageName != ownPackageName) {
            // User switched away from the previously unlocked app; if timeout is Instant, clear it.
            lastForegroundUnlockedPackage = null
        }
    }
}
