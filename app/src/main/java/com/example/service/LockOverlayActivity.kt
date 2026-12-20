package com.example.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AegisLockApplication
import com.example.R
import com.example.data.local.AuthMethod
import com.example.data.local.SecurityEventType
import com.example.data.model.VaultSettings
import com.example.security.BiometricAuthHelper
import com.example.ui.components.PinDotsRow
import com.example.ui.components.VaultLockHeader
import com.example.ui.components.VaultNumericKeypad
import com.example.ui.theme.AegisLockTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class LockOverlayActivity : FragmentActivity() {

    private var targetPackage: String = ""
    private var targetAppName: String = ""
    private var isPreview: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        readExtras(intent)

        val repository = (application as AegisLockApplication).vaultRepository
        val biometricSummary = BiometricAuthHelper.getHardwareSummary(this)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (isPreview) {
                        finish()
                    } else {
                        navigateToHomeScreen()
                    }
                }
            }
        )

        setContent {
            val settings by repository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = VaultSettings()
            )
            val (_, appIcon) = remember(targetPackage) {
                if (targetPackage.isNotBlank()) {
                    repository.getAppLabelAndIcon(targetPackage)
                } else {
                    targetAppName to null
                }
            }

            val canUseBiometric = settings.biometricEnabled && biometricSummary.capability.canAuthenticate
            val scope = rememberCoroutineScope()

            fun completeUnlock(method: String) {
                scope.launch {
                    repository.recordEvent(
                        packageName = targetPackage.ifBlank { "aegis.preview" },
                        appName = targetAppName.ifBlank { "Protected App" },
                        eventType = SecurityEventType.UNLOCK_SUCCESS,
                        authMethod = method
                    )
                    if (!isPreview && targetPackage.isNotBlank()) {
                        repository.markTemporarilyUnlocked(targetPackage)
                    }
                    activeTargetPackage = null
                    finish()
                }
            }

            fun triggerBiometric(onError: (String) -> Unit) {
                BiometricAuthHelper.authenticate(
                    activity = this@LockOverlayActivity,
                    title = getString(R.string.biometric_prompt_title, targetAppName.ifBlank { "App" }),
                    subtitle = getString(R.string.biometric_prompt_subtitle),
                    negativeButtonText = getString(R.string.biometric_prompt_negative),
                    onSuccess = { completeUnlock(AuthMethod.BIOMETRIC) },
                    onFallbackToPin = { /* User prefers PIN keypad */ },
                    onError = onError
                )
            }

            AegisLockTheme(darkTheme = true) {
                LockOverlayScreen(
                    targetAppName = targetAppName.ifBlank { "Protected App" },
                    targetIcon = appIcon,
                    isPreview = isPreview,
                    pinLength = settings.pinLength,
                    scrambleKeypad = settings.scrambleKeypad,
                    canUseBiometric = canUseBiometric,
                    autoPromptBiometric = settings.autoPromptBiometric,
                    sensorLabel = biometricSummary.sensorLabel,
                    onVerifyPin = { candidate ->
                        val verified = repository.verifyMasterPin(candidate)
                        if (verified) {
                            completeUnlock(AuthMethod.PIN)
                        } else {
                            repository.recordEvent(
                                packageName = targetPackage.ifBlank { "aegis.preview" },
                                appName = targetAppName.ifBlank { "Protected App" },
                                eventType = SecurityEventType.UNLOCK_FAILED,
                                authMethod = AuthMethod.PIN
                            )
                        }
                        verified
                    },
                    onTriggerBiometric = ::triggerBiometric,
                    onDismiss = {
                        if (isPreview) finish() else navigateToHomeScreen()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isForegroundVisible = true
        OverlayShieldController.dismiss()
    }

    override fun onPause() {
        isForegroundVisible = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
    }

    override fun onDestroy() {
        isForegroundVisible = false
        if (activeTargetPackage == targetPackage) {
            activeTargetPackage = null
        }
        super.onDestroy()
    }

    private fun readExtras(intent: Intent?) {
        targetPackage = intent?.getStringExtra(EXTRA_TARGET_PACKAGE).orEmpty()
        targetAppName = intent?.getStringExtra(EXTRA_TARGET_APP_NAME).orEmpty()
        isPreview = intent?.getBooleanExtra(EXTRA_IS_PREVIEW, false) ?: false
        activeTargetPackage = targetPackage.ifBlank { null }
    }

    private fun navigateToHomeScreen() {
        activeTargetPackage = null
        isForegroundVisible = false
        OverlayShieldController.dismiss()
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    companion object {
        private const val EXTRA_TARGET_PACKAGE = "extra_target_package"
        private const val EXTRA_TARGET_APP_NAME = "extra_target_app_name"
        private const val EXTRA_IS_PREVIEW = "extra_is_preview"

        @Volatile
        var activeTargetPackage: String? = null
            private set

        @Volatile
        var isForegroundVisible: Boolean = false
            private set

        fun launch(
            context: Context,
            targetPackage: String,
            targetAppName: String,
            isPreview: Boolean
        ) {
            val intent = buildLaunchIntent(context, targetPackage, targetAppName, isPreview)
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                // Ignore if OS blocks direct launch
            }
        }

        fun launchFromService(
            context: Context,
            targetPackage: String,
            targetAppName: String
        ) {
            val intent = buildLaunchIntent(context, targetPackage, targetAppName, isPreview = false)
            val pendingIntent = PendingIntent.getActivity(
                context,
                targetPackage.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                pendingIntent.send()
            } catch (_: Exception) {
                launch(context, targetPackage, targetAppName, isPreview = false)
            }
        }

        private fun buildLaunchIntent(
            context: Context,
            targetPackage: String,
            targetAppName: String,
            isPreview: Boolean
        ): Intent {
            return Intent(context, LockOverlayActivity::class.java).apply {
                putExtra(EXTRA_TARGET_PACKAGE, targetPackage)
                putExtra(EXTRA_TARGET_APP_NAME, targetAppName)
                putExtra(EXTRA_IS_PREVIEW, isPreview)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            }
        }
    }
}

@Composable
private fun LockOverlayScreen(
    targetAppName: String,
    targetIcon: android.graphics.drawable.Drawable?,
    isPreview: Boolean,
    pinLength: Int,
    scrambleKeypad: Boolean,
    canUseBiometric: Boolean,
    autoPromptBiometric: Boolean,
    sensorLabel: String,
    onVerifyPin: suspend (String) -> Boolean,
    onTriggerBiometric: ((String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var shakeTrigger by remember { mutableIntStateOf(0) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutRemainingSec by remember { mutableLongStateOf(0L) }
    var biometricPromptedOnce by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(canUseBiometric, autoPromptBiometric) {
        if (canUseBiometric && autoPromptBiometric && !biometricPromptedOnce) {
            biometricPromptedOnce = true
            delay(220L)
            onTriggerBiometric { msg -> errorMessage = msg }
        }
    }

    LaunchedEffect(lockoutRemainingSec) {
        if (lockoutRemainingSec > 0L) {
            delay(1_000L)
            lockoutRemainingSec -= 1L
            if (lockoutRemainingSec == 0L) {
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
                Spacer(modifier = Modifier.height(16.dp))
                VaultLockHeader(
                    title = targetAppName,
                    subtitle = if (isPreview) {
                        "Live lock screen preview — verify with biometrics or PIN"
                    } else {
                        "Protected by Mask App. Authenticate to continue."
                    },
                    targetIcon = targetIcon,
                    targetAppName = targetAppName,
                    badgeLabel = if (isPreview) "Lock Preview" else "Locked App"
                )

                Spacer(modifier = Modifier.height(28.dp))

                PinDotsRow(
                    pinLength = pinLength,
                    enteredCount = enteredPin.length,
                    isError = errorMessage != null,
                    shakeTrigger = shakeTrigger
                )

                Spacer(modifier = Modifier.height(14.dp))

                AnimatedVisibility(visible = errorMessage != null || lockoutRemainingSec > 0L) {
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
                                text = if (lockoutRemainingSec > 0L) {
                                    "Too many failed attempts. Retry in ${lockoutRemainingSec}s"
                                } else {
                                    errorMessage.orEmpty()
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                VaultNumericKeypad(
                    scrambleDigits = scrambleKeypad,
                    enabled = lockoutRemainingSec == 0L,
                    onBiometricPress = if (canUseBiometric) {
                        {
                            errorMessage = null
                            onTriggerBiometric { msg -> errorMessage = msg }
                        }
                    } else null,
                    onDigitPress = { digit ->
                        if (enteredPin.length < pinLength && lockoutRemainingSec == 0L) {
                            errorMessage = null
                            val next = enteredPin + digit
                            enteredPin = next
                            if (next.length == pinLength) {
                                scope.launch {
                                    val valid = onVerifyPin(next)
                                    if (!valid) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        failedAttempts += 1
                                        shakeTrigger += 1
                                        enteredPin = ""
                                        if (failedAttempts >= 5) {
                                            lockoutRemainingSec = 30L
                                        } else {
                                            errorMessage = "Incorrect PIN (${5 - failedAttempts} tries left)"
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

                Spacer(modifier = Modifier.height(16.dp))

                if (canUseBiometric) {
                    FilledTonalButton(
                        onClick = {
                            errorMessage = null
                            onTriggerBiometric { msg -> errorMessage = msg }
                        },
                        modifier = Modifier.testTag("overlay_biometric_cta")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Use $sensorLabel")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("overlay_cancel_button")
                ) {
                    Text(
                        text = if (isPreview) "Close Preview" else "Return to Home",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
