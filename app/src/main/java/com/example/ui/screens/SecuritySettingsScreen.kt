package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemSecurityUpdateGood
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.RelockTimeout
import com.example.ui.viewmodel.VaultUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySettingsScreen(
    uiState: VaultUiState,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleAutoPromptBiometric: (Boolean) -> Unit,
    onToggleHideNotifications: (Boolean) -> Unit,
    onTestHiddenNotification: () -> Unit,
    onTestBiometric: () -> Unit,
    onOpenBiometricSettings: () -> Unit,
    onSelectRelockTimeout: (RelockTimeout) -> Unit,
    onToggleScrambleKeypad: (Boolean) -> Unit,
    onChangeMasterPin: suspend (currentPin: String, newPin: String) -> Boolean,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onPreviewMandatoryUpdate: () -> Unit,
    onOpenStoreUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showChangePinDialog by remember { mutableStateOf(false) }

    if (showChangePinDialog) {
        ChangePinDialog(
            onDismiss = { showChangePinDialog = false },
            onSubmit = { currentPin, newPin ->
                onChangeMasterPin(currentPin, newPin)
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "biometric_card") {
                SettingsSectionCard(
                    title = "Biometric Authentication",
                    icon = Icons.Filled.Fingerprint,
                    accentTint = MaterialTheme.colorScheme.secondary
                ) {
                    Text(
                        text = "${uiState.biometricSummary.sensorLabel} · ${uiState.biometricSummary.capability.title}",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (uiState.biometricSummary.capability.canAuthenticate) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        }
                    )
                    Text(
                        text = uiState.biometricSummary.capability.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsToggleRow(
                        title = "Enable Fingerprint & Face Unlock",
                        subtitle = "Allow biometric unlock for both Mask App and locked apps",
                        checked = uiState.settings.biometricEnabled,
                        enabled = uiState.biometricSummary.capability.canAuthenticate,
                        testTag = "settings_biometric_switch",
                        onCheckedChange = onToggleBiometric
                    )

                    SettingsToggleRow(
                        title = "Auto-Prompt Biometric Prompt",
                        subtitle = "Automatically display Fingerprint / Face sheet when a locked app opens",
                        checked = uiState.settings.autoPromptBiometric,
                        enabled = uiState.settings.biometricEnabled &&
                            uiState.biometricSummary.capability.canAuthenticate,
                        testTag = "settings_auto_prompt_switch",
                        onCheckedChange = onToggleAutoPromptBiometric
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (uiState.biometricSummary.capability.canAuthenticate) {
                            OutlinedButton(
                                onClick = onTestBiometric,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_test_biometric_button")
                            ) {
                                Text("Test Biometric")
                            }
                        } else {
                            Button(
                                onClick = onOpenBiometricSettings,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_enroll_biometric_button")
                            ) {
                                Text("Enroll in Settings")
                            }
                        }
                    }
                }
            }

            item(key = "notification_privacy_card") {
                SettingsSectionCard(
                    title = "Notification Privacy",
                    icon = Icons.Filled.NotificationsOff,
                    accentTint = MaterialTheme.colorScheme.secondary
                ) {
                    SettingsToggleRow(
                        title = "Hide Locked App Notifications",
                        subtitle = "Replaces sensitive alerts with \"Notification is hidden by Mask App\" and saves them in your private vault",
                        checked = uiState.settings.hideLockedNotifications,
                        enabled = true,
                        testTag = "settings_hide_notifications_switch",
                        onCheckedChange = onToggleHideNotifications
                    )

                    Text(
                        text = if (uiState.permissionStatus.hasNotificationListenerAccess) {
                            "Notification Privacy Guard is granted and active for all locked apps."
                        } else {
                            "Grant Notification Access below so Mask App can hide locked app notifications automatically."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.permissionStatus.hasNotificationListenerAccess) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!uiState.permissionStatus.hasNotificationListenerAccess) {
                            Button(
                                onClick = onOpenNotificationListenerSettings,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_enable_notif_listener_button")
                            ) {
                                Text("Grant Access")
                            }
                        }
                        OutlinedButton(
                            onClick = onTestHiddenNotification,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_test_hidden_notif_button")
                        ) {
                            Text("Test Hidden Alert")
                        }
                    }
                }
            }

            item(key = "relock_card") {
                SettingsSectionCard(
                    title = "Re-Lock Timing & PIN",
                    icon = Icons.Filled.Timer,
                    accentTint = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "Grace period before a locked app asks for authentication again:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RelockTimeout.entries.forEach { timeout ->
                            FilterChip(
                                selected = uiState.settings.relockTimeout == timeout,
                                onClick = { onSelectRelockTimeout(timeout) },
                                label = { Text(timeout.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("relock_${timeout.name.lowercase()}")
                            )
                        }
                    }

                    Text(
                        text = uiState.settings.relockTimeout.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsToggleRow(
                        title = "Scramble PIN Keypad",
                        subtitle = "Randomizes keypad digit positions on every lock screen to block shoulder surfing",
                        checked = uiState.settings.scrambleKeypad,
                        enabled = true,
                        testTag = "settings_scramble_switch",
                        onCheckedChange = onToggleScrambleKeypad
                    )

                    OutlinedButton(
                        onClick = { showChangePinDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_change_pin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Change Master PIN")
                    }
                }
            }

            item(key = "permissions_card") {
                SettingsSectionCard(
                    title = "System Permissions",
                    icon = Icons.Filled.Security,
                    accentTint = MaterialTheme.colorScheme.tertiary
                ) {
                    SystemPermissionItem(
                        title = "Usage Access",
                        subtitle = "Required to detect foreground app launches",
                        granted = uiState.permissionStatus.hasUsageAccess,
                        buttonTag = "settings_usage_button",
                        onClick = onOpenUsageAccessSettings
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SystemPermissionItem(
                        title = "Display Over Other Apps",
                        subtitle = "Required to show the biometric lock overlay immediately",
                        granted = uiState.permissionStatus.hasOverlayPermission,
                        buttonTag = "settings_overlay_button",
                        onClick = onOpenOverlaySettings
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SystemPermissionItem(
                        title = "Notification Privacy Access",
                        subtitle = "Hides locked app notifications as \"Notification is hidden by Mask App\"",
                        granted = uiState.permissionStatus.hasNotificationListenerAccess,
                        buttonTag = "settings_notif_listener_button",
                        onClick = onOpenNotificationListenerSettings
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SystemPermissionItem(
                        title = "Unrestricted Background & Auto-Launch",
                        subtitle = "Required on OPPO, Xiaomi, Vivo & Android 14+ to prevent freezing",
                        granted = uiState.permissionStatus.hasUnrestrictedBattery,
                        buttonTag = "settings_battery_button",
                        onClick = onOpenBatterySettings
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SystemPermissionItem(
                            title = "Protection Status Notification",
                            subtitle = "Keeps the Mask App monitor active in the background",
                            granted = uiState.permissionStatus.hasNotificationPermission,
                            buttonTag = "settings_notification_button",
                            onClick = onRequestNotificationPermission
                        )
                    }
                }
            }

            item(key = "app_update_card") {
                SettingsSectionCard(
                    title = "App Version & Updates",
                    icon = Icons.Filled.SystemSecurityUpdateGood,
                    accentTint = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Mask App v${uiState.updateInfo.installedVersionName} (Build ${uiState.updateInfo.installedVersionCode})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Developed by ${uiState.updateInfo.developerName} · Mandatory updates enforced",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPreviewMandatoryUpdate,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_preview_mandatory_update_button")
                        ) {
                            Text("Update Notice")
                        }
                        Button(
                            onClick = onOpenStoreUpdate,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_check_play_store_button")
                        ) {
                            Text("Check Store")
                        }
                    }
                }
            }

            item(key = "privacy_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Ad-Free & Zero-Network Guarantee",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Mask App by ${uiState.updateInfo.developerName} requests zero internet permission, contains no ad SDKs or trackers, and verifies biometrics exclusively via Android's hardware-backed BiometricPrompt API.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentTint: androidx.compose.ui.graphics.Color,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SystemPermissionItem(
    title: String,
    subtitle: String,
    granted: Boolean,
    buttonTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        if (granted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "$title active",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Active",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            TextButton(
                onClick = onClick,
                modifier = Modifier.testTag(buttonTag)
            ) {
                Text("Configure")
            }
        }
    }
}

@Composable
private fun ChangePinDialog(
    onDismiss: () -> Unit,
    onSubmit: suspend (currentPin: String, newPin: String) -> Boolean
) {
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Dialpad,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Change Master PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { value ->
                        currentPin = value.filter { it.isDigit() }.take(6)
                        errorText = null
                    },
                    label = { Text("Current PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_pin_current_input")
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { value ->
                        newPin = value.filter { it.isDigit() }.take(6)
                        errorText = null
                    },
                    label = { Text("New PIN (4 or 6 digits)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_pin_new_input")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { value ->
                        confirmPin = value.filter { it.isDigit() }.take(6)
                        errorText = null
                    },
                    label = { Text("Confirm New PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_pin_confirm_input")
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        currentPin.length !in 4..6 -> errorText = "Enter your current PIN."
                        newPin.length != 4 && newPin.length != 6 -> errorText = "New PIN must be 4 or 6 digits."
                        newPin != confirmPin -> errorText = "New PIN confirmation does not match."
                        else -> {
                            scope.launch {
                                val updated = onSubmit(currentPin, newPin)
                                if (updated) {
                                    onDismiss()
                                } else {
                                    errorText = "Current PIN is incorrect."
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("change_pin_save_button")
            ) {
                Text("Save PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
