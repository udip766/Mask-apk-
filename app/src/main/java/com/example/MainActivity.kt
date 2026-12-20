package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.security.AppUpdateManager
import com.example.security.BiometricAuthHelper
import com.example.security.PermissionHelper
import com.example.service.LockOverlayActivity
import com.example.ui.screens.ActivityLogScreen
import com.example.ui.screens.AppsVaultScreen
import com.example.ui.screens.LaunchSplashScreen
import com.example.ui.screens.MandatoryUpdateScreen
import com.example.ui.screens.SecuritySettingsScreen
import com.example.ui.screens.VaultGateScreen
import com.example.ui.screens.VaultSetupScreen
import com.example.ui.theme.AegisLockTheme
import com.example.ui.viewmodel.VaultUiState
import com.example.ui.viewmodel.VaultViewModel

private enum class VaultTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    APPS("Apps", Icons.Filled.Apps, Icons.Outlined.Apps),
    ACTIVITY("Activity", Icons.Filled.History, Icons.Outlined.History),
    SECURITY("Security", Icons.Filled.Security, Icons.Outlined.Security)
}

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            AegisLockTheme(darkTheme = true) {
                AegisLockRoot(activity = this)
            }
        }
    }
}

@Composable
private fun AegisLockRoot(
    activity: FragmentActivity,
    viewModel: VaultViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var showLaunchSplash by rememberSaveable { mutableStateOf(true) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshEnvironment(activity)
        if (!granted) {
            viewModel.showMessage("Notification permission allows Mask App to stay visible while guarding apps.")
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshEnvironment(activity)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun launchBiometricPrompt(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        BiometricAuthHelper.authenticate(
            activity = activity,
            title = title,
            subtitle = subtitle,
            negativeButtonText = activity.getString(R.string.biometric_prompt_negative),
            onSuccess = onSuccess,
            onFallbackToPin = { /* User switched to PIN keypad */ },
            onError = onError
        )
    }

    when {
        showLaunchSplash -> {
            LaunchSplashScreen(
                onSplashFinished = { showLaunchSplash = false }
            )
        }

        uiState.isLoading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        uiState.isMandatoryUpdatePending -> {
            val prevLabel = when (uiState.settings.appliedVersionCode) {
                0, 1 -> "v1.0"
                2 -> "v2.0.0"
                else -> "v${uiState.updateInfo.installedVersionName}"
            }
            MandatoryUpdateScreen(
                updateInfo = uiState.updateInfo,
                previousVersionLabel = prevLabel,
                onApplyUpdate = { viewModel.applyMandatoryUpdate() },
                onOpenStoreUpdate = {
                    val opened = AppUpdateManager.openStoreUpdatePage(activity)
                    if (!opened) {
                        viewModel.showMessage("Unable to open Google Play Store on this device.")
                    }
                }
            )
        }

        !uiState.settings.isSetupComplete -> {
            VaultSetupScreen(
                biometricSummary = uiState.biometricSummary,
                onTestBiometric = { onSuccess, onError ->
                    launchBiometricPrompt(
                        title = activity.getString(R.string.biometric_vault_title),
                        subtitle = activity.getString(R.string.biometric_vault_subtitle),
                        onSuccess = onSuccess,
                        onError = onError
                    )
                },
                onCompleteSetup = { pin, enableBiometric ->
                    viewModel.completeSetup(pin, enableBiometric)
                }
            )
        }

        !uiState.isVaultUnlocked -> {
            VaultGateScreen(
                settings = uiState.settings,
                biometricSummary = uiState.biometricSummary,
                onVerifyPin = { candidate -> viewModel.verifyVaultPin(candidate) },
                onTriggerBiometric = { onError ->
                    launchBiometricPrompt(
                        title = activity.getString(R.string.biometric_vault_title),
                        subtitle = activity.getString(R.string.biometric_vault_subtitle),
                        onSuccess = { viewModel.onBiometricVaultUnlocked() },
                        onError = onError
                    )
                }
            )
        }

        else -> {
            VaultDashboardShell(
                uiState = uiState,
                onLockVault = { viewModel.lockVaultNow() },
                onToggleProtection = { enabled ->
                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !PermissionHelper.hasNotificationPermission(activity)
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    viewModel.setProtectionEnabled(activity, enabled)
                },
                onToggleAppLock = { app -> viewModel.toggleAppLock(app) },
                onTestAppLock = { app ->
                    LockOverlayActivity.launch(
                        context = activity,
                        targetPackage = app.packageName,
                        targetAppName = app.appName,
                        isPreview = true
                    )
                },
                onPreviewDefaultLock = {
                    val sampleApp = uiState.allApps.firstOrNull { it.isLocked }
                        ?: uiState.allApps.firstOrNull()
                    LockOverlayActivity.launch(
                        context = activity,
                        targetPackage = sampleApp?.packageName.orEmpty(),
                        targetAppName = sampleApp?.appName ?: "Mask App Preview",
                        isPreview = true
                    )
                },
                onLockAllVisible = { viewModel.lockAllVisibleApps() },
                onUnlockAll = { viewModel.unlockAllApps() },
                onSearchChange = { viewModel.onSearchQueryChange(it) },
                onFilterSelect = { viewModel.onFilterSelected(it) },
                onToggleSystemApps = { viewModel.onToggleShowSystemApps(it) },
                onClearLog = { viewModel.clearSecurityLog() },
                onDeleteMaskedNotification = { viewModel.deleteMaskedNotification(it) },
                onClearMaskedNotifications = { viewModel.clearMaskedNotifications() },
                onToggleBiometric = { viewModel.setBiometricEnabled(it) },
                onToggleAutoPromptBiometric = { viewModel.setAutoPromptBiometric(it) },
                onToggleHideNotifications = { viewModel.setHideLockedNotifications(it) },
                onTestHiddenNotification = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !PermissionHelper.hasNotificationPermission(activity)
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.sendTestHiddenNotification(activity)
                    }
                },
                onTestBiometric = {
                    launchBiometricPrompt(
                        title = "Verify Biometric Sensor",
                        subtitle = "Confirm Fingerprint or Face Unlock works cleanly",
                        onSuccess = { viewModel.showMessage("Biometric verification succeeded!") },
                        onError = { err -> viewModel.showMessage(err) }
                    )
                },
                onOpenBiometricSettings = {
                    PermissionHelper.openBiometricEnrollSettings(activity)
                },
                onSelectRelockTimeout = { viewModel.setRelockTimeout(it) },
                onToggleScrambleKeypad = { viewModel.setScrambleKeypad(it) },
                onChangeMasterPin = { current, next -> viewModel.changeMasterPin(current, next) },
                onOpenUsageAccessSettings = {
                    PermissionHelper.openUsageAccessSettings(activity)
                },
                onOpenOverlaySettings = {
                    PermissionHelper.openOverlaySettings(activity)
                },
                onOpenNotificationListenerSettings = {
                    PermissionHelper.openNotificationListenerSettings(activity)
                },
                onOpenBatterySettings = {
                    PermissionHelper.openBatteryOptimizationSettings(activity)
                },
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onPreviewMandatoryUpdate = { viewModel.previewMandatoryUpdate() },
                onOpenStoreUpdate = {
                    val opened = AppUpdateManager.openStoreUpdatePage(activity)
                    if (!opened) {
                        viewModel.showMessage("Google Play Store is not available on this device.")
                    }
                },
                onConsumeSnackbar = { viewModel.consumeSnackbar() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultDashboardShell(
    uiState: VaultUiState,
    onLockVault: () -> Unit,
    onToggleProtection: (Boolean) -> Unit,
    onToggleAppLock: (com.example.data.model.InstalledApp) -> Unit,
    onTestAppLock: (com.example.data.model.InstalledApp) -> Unit,
    onPreviewDefaultLock: () -> Unit,
    onLockAllVisible: () -> Unit,
    onUnlockAll: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (com.example.ui.viewmodel.AppFilter) -> Unit,
    onToggleSystemApps: (Boolean) -> Unit,
    onClearLog: () -> Unit,
    onDeleteMaskedNotification: (Long) -> Unit,
    onClearMaskedNotifications: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleAutoPromptBiometric: (Boolean) -> Unit,
    onToggleHideNotifications: (Boolean) -> Unit,
    onTestHiddenNotification: () -> Unit,
    onTestBiometric: () -> Unit,
    onOpenBiometricSettings: () -> Unit,
    onSelectRelockTimeout: (com.example.data.model.RelockTimeout) -> Unit,
    onToggleScrambleKeypad: (Boolean) -> Unit,
    onChangeMasterPin: suspend (String, String) -> Boolean,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onPreviewMandatoryUpdate: () -> Unit,
    onOpenStoreUpdate: () -> Unit,
    onConsumeSnackbar: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(VaultTab.APPS) }
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = selectedTab != VaultTab.APPS) {
        selectedTab = VaultTab.APPS
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onConsumeSnackbar()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_mask_app_logo),
                                contentDescription = "Mask App Logo",
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Mask App",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onLockVault,
                            modifier = Modifier.testTag("top_bar_lock_vault_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Lock Mask App Vault",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        VaultTab.entries.forEach { tab ->
                            val selected = tab == selectedTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        VaultTab.entries.forEach { tab ->
                            val selected = tab == selectedTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        VaultTab.APPS -> AppsVaultScreen(
                            uiState = uiState,
                            onToggleProtection = onToggleProtection,
                            onToggleAppLock = onToggleAppLock,
                            onTestAppLock = onTestAppLock,
                            onPreviewDefaultLock = onPreviewDefaultLock,
                            onLockAllVisible = onLockAllVisible,
                            onUnlockAll = onUnlockAll,
                            onSearchChange = onSearchChange,
                            onFilterSelect = onFilterSelect,
                            onToggleSystemApps = onToggleSystemApps,
                            onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                            onOpenOverlaySettings = onOpenOverlaySettings,
                            onOpenBatterySettings = onOpenBatterySettings,
                            onOpenNotificationListenerSettings = onOpenNotificationListenerSettings
                        )

                        VaultTab.ACTIVITY -> ActivityLogScreen(
                            uiState = uiState,
                            onClearLog = onClearLog,
                            onDeleteMaskedNotification = onDeleteMaskedNotification,
                            onClearMaskedNotifications = onClearMaskedNotifications
                        )

                        VaultTab.SECURITY -> SecuritySettingsScreen(
                            uiState = uiState,
                            onToggleBiometric = onToggleBiometric,
                            onToggleAutoPromptBiometric = onToggleAutoPromptBiometric,
                            onToggleHideNotifications = onToggleHideNotifications,
                            onTestHiddenNotification = onTestHiddenNotification,
                            onTestBiometric = onTestBiometric,
                            onOpenBiometricSettings = onOpenBiometricSettings,
                            onSelectRelockTimeout = onSelectRelockTimeout,
                            onToggleScrambleKeypad = onToggleScrambleKeypad,
                            onChangeMasterPin = onChangeMasterPin,
                            onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                            onOpenOverlaySettings = onOpenOverlaySettings,
                            onOpenNotificationListenerSettings = onOpenNotificationListenerSettings,
                            onOpenBatterySettings = onOpenBatterySettings,
                            onRequestNotificationPermission = onRequestNotificationPermission,
                            onPreviewMandatoryUpdate = onPreviewMandatoryUpdate,
                            onOpenStoreUpdate = onOpenStoreUpdate
                        )
                    }
                }
            }
        }
    }
}
