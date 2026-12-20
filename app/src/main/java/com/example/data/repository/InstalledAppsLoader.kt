package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import com.example.data.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsLoader(private val context: Context) {

    suspend fun loadLaunchableApps(lockedPackages: Set<String>): List<InstalledApp> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }

            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    mainIntent,
                    PackageManager.ResolveInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }

            val ownPackage = context.packageName
            val seen = LinkedHashSet<String>()
            val result = mutableListOf<InstalledApp>()

            for (info in resolved) {
                val activityInfo = info.activityInfo ?: continue
                val pkg = activityInfo.packageName ?: continue
                if (pkg == ownPackage || !seen.add(pkg)) continue

                val appInfo = activityInfo.applicationInfo
                val label = info.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrBlank() }
                    ?: pkg
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                val category = resolveCategoryLabel(appInfo)
                val icon = try {
                    info.loadIcon(pm)
                } catch (_: Exception) {
                    null
                }

                result.add(
                    InstalledApp(
                        packageName = pkg,
                        appName = label,
                        category = category,
                        isSystemApp = isSystem,
                        isLocked = pkg in lockedPackages,
                        icon = icon
                    )
                )
            }

            result.sortedWith(
                compareByDescending<InstalledApp> { it.isLocked }
                    .thenBy { it.appName.lowercase() }
            )
        }

    fun loadAppLabelAndIcon(packageName: String): Pair<String, Drawable?> {
        val pm = context.packageManager
        return try {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            val label = pm.getApplicationLabel(appInfo).toString()
            val icon = pm.getApplicationIcon(appInfo)
            label to icon
        } catch (_: Exception) {
            packageName to null
        }
    }

    private fun resolveCategoryLabel(appInfo: ApplicationInfo): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return "App"
        return when (appInfo.category) {
            ApplicationInfo.CATEGORY_SOCIAL -> "Social"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
            ApplicationInfo.CATEGORY_GAME -> "Games"
            ApplicationInfo.CATEGORY_VIDEO -> "Video"
            ApplicationInfo.CATEGORY_AUDIO -> "Audio"
            ApplicationInfo.CATEGORY_IMAGE -> "Photos"
            ApplicationInfo.CATEGORY_MAPS -> "Navigation"
            ApplicationInfo.CATEGORY_NEWS -> "News"
            else -> if ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0) "System" else "Utility"
        }
    }
}
