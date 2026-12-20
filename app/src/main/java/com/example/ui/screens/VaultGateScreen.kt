package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.VaultSettings
import com.example.security.BiometricHardwareSummary
import com.example.ui.components.PinDotsRow
import com.example.ui.components.VaultLockHeader
import com.example.ui.components.VaultNumericKeypad
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun VaultGateScreen(
    settings: VaultSettings,
    biometricSummary: BiometricHardwareSummary,
    onVerifyPin: suspend (String) -> Boolean,
    onTriggerBiometric: (onError: (String) -> Unit) -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var shakeTrigger by remember { mutableIntStateOf(0) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutSec by remember { mutableLongStateOf(0L) }
    var autoPrompted by remember { mutableStateOf(false) }

    val canUseBiometric = settings.biometricEnabled && biometricSummary.capability.canAuthenticate
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(canUseBiometric, settings.autoPromptBiometric) {
        if (canUseBiometric && settings.autoPromptBiometric && !autoPrompted) {
            autoPrompted = true
            delay(200L)
            onTriggerBiometric { err -> errorMessage = err }
        }
    }

    LaunchedEffect(lockoutSec) {
        if (lockoutSec > 0L) {
            delay(1_000L)
            lockoutSec -= 1L
            if (lockoutSec == 0L) {
                failedAttempts = 0
                errorMessage = null
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.widthIn(max = 440.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(20.dp))
                VaultLockHeader(
                    title = "Mask App Vault",
                    subtitle = "Authenticate with ${if (canUseBiometric) biometricSummary.sensorLabel + " or " else ""}Master PIN",
                    badgeLabel = "Vault Locked"
                )

                Spacer(modifier = Modifier.height(28.dp))

                PinDotsRow(
                    pinLength = settings.pinLength,
                    enteredCount = enteredPin.length,
                    isError = errorMessage != null,
                    shakeTrigger = shakeTrigger
                )

                Spacer(modifier = Modifier.height(14.dp))

                AnimatedVisibility(visible = errorMessage != null || lockoutSec > 0L) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (lockoutSec > 0L) {
                                    "Vault locked for ${lockoutSec}s after failed attempts"
                                } else {
                                    errorMessage.orEmpty()
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                VaultNumericKeypad(
                    scrambleDigits = settings.scrambleKeypad,
                    enabled = lockoutSec == 0L,
                    onBiometricPress = if (canUseBiometric) {
                        {
                            errorMessage = null
                            onTriggerBiometric { err -> errorMessage = err }
                        }
                    } else null,
                    onDigitPress = { digit ->
                        if (enteredPin.length < settings.pinLength && lockoutSec == 0L) {
                            errorMessage = null
                            val next = enteredPin + digit
                            enteredPin = next
                            if (next.length == settings.pinLength) {
                                scope.launch {
                                    val ok = onVerifyPin(next)
                                    if (!ok) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        failedAttempts += 1
                                        shakeTrigger += 1
                                        enteredPin = ""
                                        if (failedAttempts >= 5) {
                                            lockoutSec = 30L
                                        } else {
                                            errorMessage = "Incorrect PIN (${5 - failedAttempts} attempts remaining)"
                                        }
                                    }
                                }
                            }
                        }
                    },
                    onBackspacePress = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                            errorMessage = null
                        }
                    }
                )

                if (canUseBiometric) {
                    Spacer(modifier = Modifier.height(18.dp))
                    FilledTonalButton(
                        onClick = {
                            errorMessage = null
                            onTriggerBiometric { err -> errorMessage = err }
                        },
                        modifier = Modifier.testTag("vault_gate_biometric_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Unlock with ${biometricSummary.sensorLabel}")
                    }
                }
            }
        }
    }
}
