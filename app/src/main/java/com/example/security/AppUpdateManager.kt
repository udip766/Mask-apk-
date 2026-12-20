package com.example.security

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig

data class MandatoryUpdateInfo(
    val installedVersionName: String,
    val installedVersionCode: Int,
    val requiredVersionName: String,
    val requiredVersionCode: Int,
    val developerName: String,
    val isMandatory: Boolean,
    val isExternalStoreUpgradeRequired: Boolean,
    val releaseHighlights: List<String>
)

object AppUpdateManager {

    const val DEVELOPER_NAME = "Udipth S"
    const val MIN_REQUIRED_VERSION_CODE = 3
    const val LATEST_VERSION_NAME = "2.1.0"

    fun getUpdateInfo(): MandatoryUpdateInfo {
        val currentCode = BuildConfig.VERSION_CODE
        val currentName = BuildConfig.VERSION_NAME
        return MandatoryUpdateInfo(
            installedVersionName = currentName,
            installedVersionCode = currentCode,
            requiredVersionName = LATEST_VERSION_NAME,
            requiredVersionCode = MIN_REQUIRED_VERSION_CODE,
            developerName = DEVELOPER_NAME,
            isMandatory = true,
            isExternalStoreUpgradeRequired = currentCode < MIN_REQUIRED_VERSION_CODE,
            releaseHighlights = listOf(
                "New Notification Privacy: replaces locked app alerts with \"Notification is hidden by Mask App\"",
                "Private Hidden Notifications inbox stored securely inside your locked Mask App vault",
                "Brand new official Mask App logo & hardened compatibility across OPPO, Xiaomi, Samsung, Vivo & all Android 7–16 devices",
                "Mandatory security & biometric reliability upgrade — 100% Ad-Free"
            )
        )
    }

    fun requiresMandatoryUpdateAction(lastAppliedVersionCode: Int): Boolean {
        return lastAppliedVersionCode < MIN_REQUIRED_VERSION_CODE ||
            BuildConfig.VERSION_CODE < MIN_REQUIRED_VERSION_CODE
    }

    fun openStoreUpdatePage(context: Context): Boolean {
        val packageName = context.packageName
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$packageName")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return try {
            context.startActivity(marketIntent)
            true
        } catch (_: ActivityNotFoundException) {
            try {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(webIntent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
