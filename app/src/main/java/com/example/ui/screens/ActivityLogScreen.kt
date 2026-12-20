package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemSecurityUpdateGood
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AuthMethod
import com.example.data.local.MaskedNotificationEntity
import com.example.data.local.SecurityEventEntity
import com.example.data.local.SecurityEventType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.VaultUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ActivitySubTab(val label: String) {
    HIDDEN_NOTIFICATIONS("Hidden Alerts"),
    SECURITY_LOG("Security Log")
}

@Composable
fun ActivityLogScreen(
    uiState: VaultUiState,
    onClearLog: () -> Unit,
    onDeleteMaskedNotification: (Long) -> Unit,
    onClearMaskedNotifications: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by rememberSaveable { mutableStateOf(ActivitySubTab.HIDDEN_NOTIFICATIONS) }
    var showClearDialog by remember { mutableStateOf(false) }

    val unlockSuccessCount = remember(uiState.securityEvents) {
        uiState.securityEvents.count { it.eventType == SecurityEventType.UNLOCK_SUCCESS }
    }
    val hiddenAlertCount = uiState.maskedNotifications.size
    val failedCount = remember(uiState.securityEvents) {
        uiState.securityEvents.count { it.eventType == SecurityEventType.UNLOCK_FAILED }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = {
                Text(
                    if (selectedSubTab == ActivitySubTab.HIDDEN_NOTIFICATIONS) {
                        "Clear Hidden Notifications?"
                    } else {
                        "Clear Security Log?"
                    }
                )
            },
            text = {
                Text(
                    if (selectedSubTab == ActivitySubTab.HIDDEN_NOTIFICATIONS) {
                        "All masked notifications stored in your private Mask App vault will be removed."
                    } else {
                        "All locally recorded unlock and vault activity events will be removed."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        if (selectedSubTab == ActivitySubTab.HIDDEN_NOTIFICATIONS) {
                            onClearMaskedNotifications()
                        } else {
                            onClearLog()
                        }
                    },
                    modifier = Modifier.testTag("confirm_clear_log_button")
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "stats_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AuditMetricCard(
                            label = "Hidden Alerts",
                            value = hiddenAlertCount.toString(),
                            accentColor = MaterialTheme.colorScheme.secondary,
                            icon = Icons.Filled.NotificationsOff,
                            modifier = Modifier.weight(1f)
                        )
                        AuditMetricCard(
                            label = "Verified Unlocks",
                            value = unlockSuccessCount.toString(),
                            accentColor = MaterialTheme.colorScheme.primary,
                            icon = Icons.Filled.LockOpen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AuditMetricCard(
                            label = "Failed Attempts",
                            value = failedCount.toString(),
                            accentColor = MaterialTheme.colorScheme.error,
                            icon = Icons.Filled.GppBad,
                            modifier = Modifier.weight(1f)
                        )
                        AuditMetricCard(
                            label = "Protected Apps",
                            value = uiState.lockedCount.toString(),
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            icon = Icons.Filled.Shield,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item(key = "subtab_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActivitySubTab.entries.forEach { tab ->
                            val badge = if (tab == ActivitySubTab.HIDDEN_NOTIFICATIONS && hiddenAlertCount > 0) {
                                " ($hiddenAlertCount)"
                            } else {
                                ""
                            }
                            FilterChip(
                                selected = selectedSubTab == tab,
                                onClick = { selectedSubTab = tab },
                                label = { Text("${tab.label}$badge") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("activity_subtab_${tab.name.lowercase()}")
                            )
                        }
                    }

                    val canClear = (selectedSubTab == ActivitySubTab.HIDDEN_NOTIFICATIONS &&
                        uiState.maskedNotifications.isNotEmpty()) ||
                        (selectedSubTab == ActivitySubTab.SECURITY_LOG &&
                            uiState.securityEvents.isNotEmpty())
                    if (canClear) {
                        TextButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier.testTag("clear_activity_log_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }
            }

            when (selectedSubTab) {
                ActivitySubTab.HIDDEN_NOTIFICATIONS -> {
                    if (uiState.maskedNotifications.isEmpty()) {
                        item(key = "empty_hidden_notifications") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "Private Notification Vault",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "When locked apps receive notifications, Mask App replaces them on your lock screen with \"Notification is hidden by Mask App\" and saves the private details safely here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = uiState.maskedNotifications,
                            key = { "masked_${it.id}" }
                        ) { item ->
                            MaskedNotificationCard(
                                item = item,
                                onDelete = { onDeleteMaskedNotification(item.id) }
                            )
                        }
                    }
                }

                ActivitySubTab.SECURITY_LOG -> {
                    if (uiState.securityEvents.isEmpty()) {
                        item(key = "empty_events") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "No security events yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Biometric unlocks, PIN verifications, hidden alerts, and failed attempts appear here privately on-device.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = uiState.securityEvents,
                            key = { "event_${it.id}" }
                        ) { event ->
                            SecurityEventRow(event = event)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun MaskedNotificationCard(
    item: MaskedNotificationEntity,
    onDelete: () -> Unit
) {
    val formattedTime = remember(item.receivedAt) {
        SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date(item.receivedAt))
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.appName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = item.originalTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = item.originalPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_masked_notif_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss hidden notification",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AuditMetricCard(
    label: String,
    value: String,
    accentColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SecurityEventRow(event: SecurityEventEntity) {
    val (icon, tint, actionLabel) = when (event.eventType) {
        SecurityEventType.UNLOCK_SUCCESS -> Triple(
            if (event.authMethod == AuthMethod.BIOMETRIC) Icons.Filled.Fingerprint else Icons.Filled.LockOpen,
            if (event.authMethod == AuthMethod.BIOMETRIC) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
            "Unlocked via ${event.authMethod}"
        )
        SecurityEventType.UNLOCK_FAILED -> Triple(
            Icons.Filled.GppBad,
            MaterialTheme.colorScheme.error,
            "Failed ${event.authMethod} attempt"
        )
        SecurityEventType.APP_LOCKED -> Triple(
            Icons.Filled.Lock,
            MaterialTheme.colorScheme.primary,
            "Added to Vault"
        )
        SecurityEventType.APP_UNLOCKED -> Triple(
            Icons.Filled.LockOpen,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Removed from Vault"
        )
        SecurityEventType.PROTECTION_STARTED -> Triple(
            Icons.Filled.Shield,
            MaterialTheme.colorScheme.primary,
            "Real-time protection enabled"
        )
        SecurityEventType.PROTECTION_STOPPED -> Triple(
            Icons.Filled.Shield,
            MaterialTheme.colorScheme.tertiary,
            "Real-time protection paused"
        )
        SecurityEventType.PIN_CHANGED -> Triple(
            Icons.Filled.Key,
            MaterialTheme.colorScheme.secondary,
            "Master PIN configured"
        )
        SecurityEventType.APP_UPDATED -> Triple(
            Icons.Filled.SystemSecurityUpdateGood,
            MaterialTheme.colorScheme.primary,
            "Mandatory security update applied"
        )
        SecurityEventType.NOTIFICATION_HIDDEN -> Triple(
            Icons.Filled.NotificationsOff,
            MaterialTheme.colorScheme.secondary,
            "Notification is hidden by Mask App"
        )
        else -> Triple(
            Icons.Filled.Shield,
            MaterialTheme.colorScheme.onSurfaceVariant,
            event.eventType
        )
    }

    val formattedTime = remember(event.timestamp) {
        SimpleDateFormat("MMM d · HH:mm:ss", Locale.getDefault()).format(Date(event.timestamp))
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tint.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (event.eventType == SecurityEventType.UNLOCK_FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
