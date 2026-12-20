package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.security.BiometricHardwareSummary
import com.example.ui.components.PinDotsRow
import com.example.ui.components.VaultLockHeader
import com.example.ui.components.VaultNumericKeypad

private enum class SetupStep {
    CREATE_PIN,
    CONFIRM_PIN,
    BIOMETRIC_READY
}

@Composable
fun VaultSetupScreen(
    biometricSummary: BiometricHardwareSummary,
    onTestBiometric: (onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onCompleteSetup: (pin: String, enableBiometric: Boolean) -> Unit
) {
    var step by remember { mutableStateOf(SetupStep.CREATE_PIN) }
    var pinLength by remember { mutableIntStateOf(4) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var shakeTrigger by remember { mutableIntStateOf(0) }
    var enableBiometric by remember(biometricSummary) {
        mutableStateOf(biometricSummary.capability.canAuthenticate)
    }
    var biometricVerified by remember { mutableStateOf(false) }

    BackHandler(enabled = step != SetupStep.CREATE_PIN) {
        when (step) {
            SetupStep.CONFIRM_PIN -> {
                confirmPin = ""
                errorMessage = null
                step = SetupStep.CREATE_PIN
            }
            SetupStep.BIOMETRIC_READY -> {
                confirmPin = ""
                step = SetupStep.CONFIRM_PIN
            }
            SetupStep.CREATE_PIN -> Unit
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
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Step Progress Indicator
            Row(
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SetupStep.entries.forEachIndexed { index, item ->
                    val active = index <= step.ordinal
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .background(
                                color = if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                shape = RoundedCornerShape(999.dp)
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            AnimatedContent(
                targetState = step,
                modifier = Modifier.widthIn(max = 460.dp),
                label = "setup_step_content"
            ) { currentStep ->
                when (currentStep) {
                    SetupStep.CREATE_PIN -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            VaultLockHeader(
                                title = "Create Vault PIN",
                                subtitle = "Protect your apps with a private local PIN and biometric unlock. Zero ads, zero tracking.",
                                badgeLabel = "Step 1 of 3 · Private Vault"
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(4, 6).forEach { length ->
                                    FilterChip(
                                        selected = pinLength == length,
                                        onClick = {
                                            pinLength = length
                                            firstPin = ""
                                            errorMessage = null
                                        },
                                        label = { Text("$length-Digit PIN") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.testTag("pin_length_$length")
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(22.dp))

                            PinDotsRow(
                                pinLength = pinLength,
                                enteredCount = firstPin.length,
                                isError = false,
                                shakeTrigger = 0
                            )

                            Spacer(modifier = Modifier.height(28.dp))

                            VaultNumericKeypad(
                                onDigitPress = { digit ->
                                    if (firstPin.length < pinLength) {
                                        val next = firstPin + digit
                                        firstPin = next
                                        if (next.length == pinLength) {
                                            confirmPin = ""
                                            errorMessage = null
                                            step = SetupStep.CONFIRM_PIN
                                        }
                                    }
                                },
                                onBackspacePress = {
                                    if (firstPin.isNotEmpty()) {
                                        firstPin = firstPin.dropLast(1)
                                    }
                                }
                            )
                        }
                    }

                    SetupStep.CONFIRM_PIN -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            VaultLockHeader(
                                title = "Confirm Vault PIN",
                                subtitle = "Re-enter your $pinLength-digit Master PIN to seal your vault.",
                                badgeLabel = "Step 2 of 3 · Verify PIN"
                            )

                            Spacer(modifier = Modifier.height(24.dp))

                            PinDotsRow(
                                pinLength = pinLength,
                                enteredCount = confirmPin.length,
                                isError = errorMessage != null,
                                shakeTrigger = shakeTrigger
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            AnimatedVisibility(visible = errorMessage != null) {
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Spacer(modifier = Modifier.height(22.dp))

                            VaultNumericKeypad(
                                onDigitPress = { digit ->
                                    if (confirmPin.length < pinLength) {
                                        errorMessage = null
                                        val next = confirmPin + digit
                                        confirmPin = next
                                        if (next.length == pinLength) {
                                            if (next == firstPin) {
                                                step = SetupStep.BIOMETRIC_READY
                                            } else {
                                                shakeTrigger += 1
                                                confirmPin = ""
                                                errorMessage = "PINs did not match. Try again."
                                            }
                                        }
                                    }
                                },
                                onBackspacePress = {
                                    if (confirmPin.isNotEmpty()) {
                                        confirmPin = confirmPin.dropLast(1)
                                        errorMessage = null
                                    }
                                }
                            )

                            Spacer(modifier = Modifier.height(14.dp))
                            TextButton(
                                onClick = {
                                    firstPin = ""
                                    confirmPin = ""
                                    errorMessage = null
                                    step = SetupStep.CREATE_PIN
                                },
                                modifier = Modifier.testTag("setup_change_pin_button")
                            ) {
                                Text("Start over with a different PIN")
                            }
                        }
                    }

                    SetupStep.BIOMETRIC_READY -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            VaultLockHeader(
                                title = "Biometric Unlock",
                                subtitle = "Use your device's Fingerprint or Face Unlock for instant one-touch app entry.",
                                badgeLabel = "Step 3 of 3 · Hardware Security"
                            )

                            Spacer(modifier = Modifier.height(24.dp))

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (enableBiometric) {
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Fingerprint,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(28.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(
                                                    text = biometricSummary.sensorLabel,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = biometricSummary.capability.title,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (biometricSummary.capability.canAuthenticate) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.tertiary
                                                    }
                                                )
                                            }
                                        }
                                        Switch(
                                            checked = enableBiometric,
                                            onCheckedChange = { enableBiometric = it },
                                            enabled = biometricSummary.capability.canAuthenticate,
                                            modifier = Modifier.testTag("setup_biometric_switch")
                                        )
                                    }

                                    Text(
                                        text = biometricSummary.capability.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    if (biometricSummary.capability.canAuthenticate) {
                                        OutlinedButton(
                                            onClick = {
                                                errorMessage = null
                                                onTestBiometric(
                                                    { biometricVerified = true },
                                                    { err -> errorMessage = err }
                                                )
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("setup_test_biometric_button")
                                        ) {
                                            Icon(
                                                imageVector = if (biometricVerified) {
                                                    Icons.Filled.CheckCircle
                                                } else {
                                                    Icons.Filled.Fingerprint
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                if (biometricVerified) {
                                                    "Biometric Verified!"
                                                } else {
                                                    "Verify ${biometricSummary.sensorLabel} Now"
                                                }
                                            )
                                        }
                                    }

                                    AnimatedVisibility(visible = errorMessage != null) {
                                        Text(
                                            text = errorMessage.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.VerifiedUser,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = "100% Ad-Free & Offline. Your PIN is salted and hashed on-device with PBKDF2-SHA256.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))

                            Button(
                                onClick = { onCompleteSetup(firstPin, enableBiometric) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("setup_finish_button"),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Activate Mask App Vault",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
