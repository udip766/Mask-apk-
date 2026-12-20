package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.RelockTimeout
import com.example.data.model.VaultSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vaultDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aegis_vault_prefs"
)

class VaultPreferences(private val context: Context) {

    private object Keys {
        val SETUP_COMPLETE = booleanPreferencesKey("setup_complete")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_LENGTH = intPreferencesKey("pin_length")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val PROTECTION_ENABLED = booleanPreferencesKey("protection_enabled")
        val RELOCK_TIMEOUT_MS = longPreferencesKey("relock_timeout_ms")
        val SCRAMBLE_KEYPAD = booleanPreferencesKey("scramble_keypad")
        val AUTO_PROMPT_BIOMETRIC = booleanPreferencesKey("auto_prompt_biometric")
        val HIDE_LOCKED_NOTIFICATIONS = booleanPreferencesKey("hide_locked_notifications")
        val APPLIED_VERSION_CODE = intPreferencesKey("applied_version_code")
    }

    val settingsFlow: Flow<VaultSettings> = context.vaultDataStore.data.map { prefs ->
        VaultSettings(
            isSetupComplete = prefs[Keys.SETUP_COMPLETE] ?: false,
            pinLength = prefs[Keys.PIN_LENGTH] ?: 4,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: true,
            protectionEnabled = prefs[Keys.PROTECTION_ENABLED] ?: false,
            relockTimeout = RelockTimeout.fromMillis(prefs[Keys.RELOCK_TIMEOUT_MS] ?: 0L),
            scrambleKeypad = prefs[Keys.SCRAMBLE_KEYPAD] ?: false,
            autoPromptBiometric = prefs[Keys.AUTO_PROMPT_BIOMETRIC] ?: true,
            hideLockedNotifications = prefs[Keys.HIDE_LOCKED_NOTIFICATIONS] ?: true,
            appliedVersionCode = prefs[Keys.APPLIED_VERSION_CODE] ?: 1
        )
    }

    suspend fun saveMasterPin(hashBase64: String, saltBase64: String, pinLength: Int, markSetupComplete: Boolean) {
        context.vaultDataStore.edit { prefs ->
            prefs[Keys.PIN_HASH] = hashBase64
            prefs[Keys.PIN_SALT] = saltBase64
            prefs[Keys.PIN_LENGTH] = pinLength
            if (markSetupComplete) {
                prefs[Keys.SETUP_COMPLETE] = true
            }
        }
    }

    suspend fun getPinCredentials(): Pair<String, String> {
        val prefs = context.vaultDataStore.data.first()
        return (prefs[Keys.PIN_HASH] ?: "") to (prefs[Keys.PIN_SALT] ?: "")
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.vaultDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setProtectionEnabled(enabled: Boolean) {
        context.vaultDataStore.edit { it[Keys.PROTECTION_ENABLED] = enabled }
    }

    suspend fun setRelockTimeout(timeout: RelockTimeout) {
        context.vaultDataStore.edit { it[Keys.RELOCK_TIMEOUT_MS] = timeout.millis }
    }

    suspend fun setScrambleKeypad(enabled: Boolean) {
        context.vaultDataStore.edit { it[Keys.SCRAMBLE_KEYPAD] = enabled }
    }

    suspend fun setAutoPromptBiometric(enabled: Boolean) {
        context.vaultDataStore.edit { it[Keys.AUTO_PROMPT_BIOMETRIC] = enabled }
    }

    suspend fun setHideLockedNotifications(enabled: Boolean) {
        context.vaultDataStore.edit { it[Keys.HIDE_LOCKED_NOTIFICATIONS] = enabled }
    }

    suspend fun setAppliedVersionCode(versionCode: Int) {
        context.vaultDataStore.edit { it[Keys.APPLIED_VERSION_CODE] = versionCode }
    }
}
