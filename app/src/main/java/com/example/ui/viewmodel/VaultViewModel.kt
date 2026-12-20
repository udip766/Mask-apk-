package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AegisLockApplication
import com.example.data.local.AuthMethod
import com.example.data.local.MaskedNotificationEntity
import com.example.data.local.SecurityEventEntity
import com.example.data.local.SecurityEventType
import com.example.data.model.InstalledApp
import com.example.data.model.PermissionStatus
import com.example.data.model.RelockTimeout
import com.example.data.model.VaultSettings
import com.example.security.AppUpdateManager
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricHardwareSummary
import com.example.security.MandatoryUpdateInfo
import com.example.security.PermissionHelper
import com.example.service.AppLockMonitorService
import com.example.service.HiddenNotificationHelper
import com.example.service.MaskNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppFilter(val label: String) {
    ALL("All"),
    LOCKED("Locked"),
    UNLOCKED("Unlocked")
}

data class VaultUiState(
    val isLoading: Boolean = true,
    val settings: VaultSettings = VaultSettings(),
    val isVaultUnlocked: Boolean = false,
    val isServiceRunning: Boolean = false,
    val isNotificationListenerConnected: Boolean = false,
    val permissionStatus: PermissionStatus = PermissionStatus(),
    val biometricSummary: BiometricHardwareSummary = BiometricHardwareSummary(
        capability = com.example.security.BiometricCapability.UNAVAILABLE,
        hasFingerprintFeature = false,
        hasFaceFeature = false
    ),
    val allApps: List<InstalledApp> = emptyList(),
    val filteredApps: List<InstalledApp> = emptyList(),
    val lockedCount: Int = 0,
    val searchQuery: String = "",
    val selectedFilter: AppFilter = AppFilter.ALL,
    val showSystemApps: Boolean = false,
    val securityEvents: List<SecurityEventEntity> = emptyList(),
    val maskedNotifications: List<MaskedNotificationEntity> = emptyList(),
    val updateInfo: MandatoryUpdateInfo = AppUpdateManager.getUpdateInfo(),
    val isMandatoryUpdatePending: Boolean = false,
    val snackbarMessage: String? = null
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as AegisLockApplication).vaultRepository

    private val _uiState = MutableStateFlow(
        VaultUiState(
            permissionStatus = PermissionHelper.getPermissionStatus(application),
            biometricSummary = BiometricAuthHelper.getHardwareSummary(application),
            isServiceRunning = AppLockMonitorService.isRunning.value,
            isNotificationListenerConnected = MaskNotificationListenerService.isConnected.value
        )
    )
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    private var cachedLockedPackages: Set<String> = emptySet()
    private var forceMandatoryUpdatePreview: Boolean = false

    init {
        observeVaultData()
    }

    private fun observeVaultData() {
        viewModelScope.launch {
            val coreFlow = combine(
                repository.settingsFlow,
                repository.lockedAppsFlow,
                repository.securityEventsFlow,
                repository.maskedNotificationsFlow
            ) { settings, lockedEntities, events, maskedNotifications ->
                CoreVaultSnapshot(
                    settings = settings,
                    lockedPackages = lockedEntities.map { it.packageName }.toSet(),
                    events = events,
                    maskedNotifications = maskedNotifications
                )
            }

            combine(
                coreFlow,
                AppLockMonitorService.isRunning,
                MaskNotificationListenerService.isConnected
            ) { snapshot, serviceRunning, listenerConnected ->
                Triple(snapshot, serviceRunning, listenerConnected)
            }.collect { (snapshot, serviceRunning, listenerConnected) ->
                val lockedSet = snapshot.lockedPackages
                cachedLockedPackages = lockedSet
                val currentApps = _uiState.value.allApps
                val updatedApps = if (currentApps.isEmpty()) {
                    repository.loadInstalledApps(lockedSet)
                } else {
                    currentApps.map { app -> app.copy(isLocked = app.packageName in lockedSet) }
                        .sortedWith(
                            compareByDescending<InstalledApp> { it.isLocked }
                                .thenBy { it.appName.lowercase() }
                        )
                }

                _uiState.update { state ->
                    val next = state.copy(
                        isLoading = false,
                        settings = snapshot.settings,
                        isServiceRunning = serviceRunning,
                        isNotificationListenerConnected = listenerConnected,
                        allApps = updatedApps,
                        lockedCount = updatedApps.count { it.isLocked },
                        securityEvents = snapshot.events,
                        maskedNotifications = snapshot.maskedNotifications,
                        isMandatoryUpdatePending = forceMandatoryUpdatePreview ||
                            AppUpdateManager.requiresMandatoryUpdateAction(snapshot.settings.appliedVersionCode)
                    )
                    next.copy(filteredApps = applyFilters(next))
                }
            }
        }
    }

    fun refreshEnvironment(context: Context) {
        val permStatus = PermissionHelper.getPermissionStatus(context)
        val bioSummary = BiometricAuthHelper.getHardwareSummary(context)
        val settings = _uiState.value.settings

        if (settings.protectionEnabled && permStatus.allCoreGranted && !AppLockMonitorService.isRunning.value) {
            AppLockMonitorService.start(context)
        }

        _uiState.update {
            it.copy(
                permissionStatus = permStatus,
                biometricSummary = bioSummary,
                isServiceRunning = AppLockMonitorService.isRunning.value,
                isNotificationListenerConnected = MaskNotificationListenerService.isConnected.value
            )
        }
        viewModelScope.launch {
            val freshApps = repository.loadInstalledApps(cachedLockedPackages)
            _uiState.update { state ->
                val next = state.copy(
                    allApps = freshApps,
                    lockedCount = freshApps.count { it.isLocked }
                )
                next.copy(filteredApps = applyFilters(next))
            }
        }
    }

    fun completeSetup(pin: String, enableBiometric: Boolean) {
        viewModelScope.launch {
            repository.setupMasterPin(pin, enableBiometric)
            _uiState.update {
                it.copy(
                    isVaultUnlocked = true,
                    snackbarMessage = "Mask App vault created. Select apps to lock."
                )
            }
        }
    }

    fun applyMandatoryUpdate() {
        viewModelScope.launch {
            val info = _uiState.value.updateInfo
            forceMandatoryUpdatePreview = false
            repository.markMandatoryUpdateApplied(
                versionCode = info.requiredVersionCode,
                versionName = info.requiredVersionName
            )
            _uiState.update {
                it.copy(
                    isMandatoryUpdatePending = false,
                    snackbarMessage = "Mask App updated to v${info.requiredVersionName}"
                )
            }
        }
    }

    fun previewMandatoryUpdate() {
        forceMandatoryUpdatePreview = true
        _uiState.update { it.copy(isMandatoryUpdatePending = true) }
    }

    suspend fun verifyVaultPin(pin: String): Boolean {
        val valid = repository.verifyMasterPin(pin)
        if (valid) {
            repository.recordEvent(
                packageName = "mask.vault",
                appName = "Mask App Vault",
                eventType = SecurityEventType.UNLOCK_SUCCESS,
                authMethod = AuthMethod.PIN
            )
            _uiState.update { it.copy(isVaultUnlocked = true) }
        } else {
            repository.recordEvent(
                packageName = "mask.vault",
                appName = "Mask App Vault",
                eventType = SecurityEventType.UNLOCK_FAILED,
                authMethod = AuthMethod.PIN
            )
        }
        return valid
    }

    fun onBiometricVaultUnlocked() {
        viewModelScope.launch {
            repository.recordEvent(
                packageName = "mask.vault",
                appName = "Mask App Vault",
                eventType = SecurityEventType.UNLOCK_SUCCESS,
                authMethod = AuthMethod.BIOMETRIC
            )
            _uiState.update { it.copy(isVaultUnlocked = true) }
        }
    }

    fun lockVaultNow() {
        _uiState.update { it.copy(isVaultUnlocked = false) }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { state ->
            val next = state.copy(searchQuery = query)
            next.copy(filteredApps = applyFilters(next))
        }
    }

    fun onFilterSelected(filter: AppFilter) {
        _uiState.update { state ->
            val next = state.copy(selectedFilter = filter)
            next.copy(filteredApps = applyFilters(next))
        }
    }

    fun onToggleShowSystemApps(show: Boolean) {
        _uiState.update { state ->
            val next = state.copy(showSystemApps = show)
            next.copy(filteredApps = applyFilters(next))
        }
    }

    fun toggleAppLock(app: InstalledApp) {
        val targetLocked = !app.isLocked
        viewModelScope.launch {
            repository.toggleAppLock(app.packageName, app.appName, targetLocked)
        }
    }

    fun lockAllVisibleApps() {
        val candidates = _uiState.value.filteredApps.filter { !it.isLocked }
        if (candidates.isEmpty()) return
        viewModelScope.launch {
            repository.lockApps(candidates)
            _uiState.update {
                it.copy(snackbarMessage = "Locked ${candidates.size} apps in your vault")
            }
        }
    }

    fun unlockAllApps() {
        if (_uiState.value.lockedCount == 0) return
        viewModelScope.launch {
            repository.unlockAllApps()
            _uiState.update {
                it.copy(snackbarMessage = "All apps unlocked")
            }
        }
    }

    fun setProtectionEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                val perms = PermissionHelper.getPermissionStatus(context)
                _uiState.update { it.copy(permissionStatus = perms) }
                if (!perms.allCoreGranted) {
                    _uiState.update {
                        it.copy(
                            snackbarMessage = "Grant Usage Access and Display Over Apps first to activate real-time locking."
                        )
                    }
                    return@launch
                }
                repository.setProtectionEnabled(true)
                val started = AppLockMonitorService.start(context)
                _uiState.update {
                    it.copy(
                        snackbarMessage = if (started) {
                            "Real-time App Lock protection is now active"
                        } else {
                            "Enable Allow Background Activity in App Info → Battery usage to start protection."
                        }
                    )
                }
            } else {
                repository.setProtectionEnabled(false)
                AppLockMonitorService.stop(context)
                repository.clearAllTemporaryUnlocks()
                _uiState.update {
                    it.copy(snackbarMessage = "Real-time protection paused")
                }
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBiometricEnabled(enabled)
        }
    }

    fun setAutoPromptBiometric(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoPromptBiometric(enabled)
        }
    }

    fun setHideLockedNotifications(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHideLockedNotifications(enabled)
        }
    }

    fun sendTestHiddenNotification(context: Context) {
        val posted = HiddenNotificationHelper.postTestMaskedAlert(context)
        if (posted) {
            viewModelScope.launch {
                repository.recordMaskedNotification(
                    packageName = "mask.test",
                    appName = "Mask App Privacy",
                    originalTitle = "Sample Private Message",
                    originalPreview = "Only visible inside Mask App after Fingerprint, Face Unlock, or PIN."
                )
            }
            showMessage("Sent test alert: \"Notification is hidden by Mask App\"")
        } else {
            showMessage("Grant Notification Permission first to display masked alerts.")
        }
    }

    fun deleteMaskedNotification(id: Long) {
        viewModelScope.launch {
            repository.deleteMaskedNotification(id)
        }
    }

    fun clearMaskedNotifications() {
        viewModelScope.launch {
            repository.clearMaskedNotifications()
            _uiState.update { it.copy(snackbarMessage = "Hidden notifications cleared") }
        }
    }

    fun setRelockTimeout(timeout: RelockTimeout) {
        viewModelScope.launch {
            repository.setRelockTimeout(timeout)
        }
    }

    fun setScrambleKeypad(enabled: Boolean) {
        viewModelScope.launch {
            repository.setScrambleKeypad(enabled)
        }
    }

    suspend fun changeMasterPin(currentPin: String, newPin: String): Boolean {
        val valid = repository.verifyMasterPin(currentPin)
        if (!valid) return false
        repository.updateMasterPin(newPin)
        _uiState.update { it.copy(snackbarMessage = "Master PIN updated securely") }
        return true
    }

    fun clearSecurityLog() {
        viewModelScope.launch {
            repository.clearSecurityEvents()
            _uiState.update { it.copy(snackbarMessage = "Security activity log cleared") }
        }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun applyFilters(state: VaultUiState): List<InstalledApp> {
        val query = state.searchQuery.trim().lowercase()
        return state.allApps.filter { app ->
            val matchesSystem = state.showSystemApps || !app.isSystemApp || app.isLocked
            val matchesFilter = when (state.selectedFilter) {
                AppFilter.ALL -> true
                AppFilter.LOCKED -> app.isLocked
                AppFilter.UNLOCKED -> !app.isLocked
            }
            val matchesQuery = query.isEmpty() ||
                app.appName.lowercase().contains(query) ||
                app.packageName.lowercase().contains(query) ||
                app.category.lowercase().contains(query)

            matchesSystem && matchesFilter && matchesQuery
        }
    }
}

private data class CoreVaultSnapshot(
    val settings: VaultSettings,
    val lockedPackages: Set<String>,
    val events: List<SecurityEventEntity>,
    val maskedNotifications: List<MaskedNotificationEntity>
)
