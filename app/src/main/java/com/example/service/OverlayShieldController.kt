package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.security.AppUpdateManager

/**
 * Fallback WindowManager TYPE_APPLICATION_OVERLAY shield.
 * On OEM skins like OPPO ColorOS, Realme UI, and Xiaomi HyperOS/MIUI, background Activity starts
 * from a Service can be throttled even when Display Over Other Apps is granted.
 * This true system overlay immediately blocks the locked app and lets the user tap a foreground
 * button to launch LockOverlayActivity with full Fingerprint/Face Unlock + Master PIN.
 */
object OverlayShieldController {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    @Volatile
    var currentPackage: String? = null
        private set

    fun show(context: Context, targetPackage: String, targetAppName: String) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            if (LockOverlayActivity.isForegroundVisible) return@post
            if (overlayView != null && currentPackage == targetPackage) return@post

            dismissInternal()

            val appContext = context.applicationContext
            val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            val view = buildShieldView(appContext, targetPackage, targetAppName)

            val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                windowType,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_FULLSCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            try {
                wm.addView(view, params)
                windowManager = wm
                overlayView = view
                currentPackage = targetPackage
            } catch (_: Exception) {
                dismissInternal()
            }
        }
    }

    fun dismiss() {
        mainHandler.post { dismissInternal() }
    }

    private fun dismissInternal() {
        val view = overlayView
        val wm = windowManager
        overlayView = null
        windowManager = null
        currentPackage = null
        if (view != null && wm != null) {
            try {
                wm.removeViewImmediate(view)
            } catch (_: Exception) {
                try {
                    wm.removeView(view)
                } catch (_: Exception) {
                    // Already detached
                }
            }
        }
    }

    private fun buildShieldView(
        context: Context,
        targetPackage: String,
        targetAppName: String
    ): View {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#FA090C10"))
            setPadding(dp(28), dp(48), dp(28), dp(48))
        }

        val badge = TextView(context).apply {
            text = "MASK APP · LOCKED"
            setTextColor(Color.parseColor("#10E5A5"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B2E26"))
                cornerRadius = dp(999).toFloat()
                setStroke(dp(1), Color.parseColor("#10E5A5"))
            }
        }
        root.addView(
            badge,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(20) }
        )

        val title = TextView(context).apply {
            text = targetAppName
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        root.addView(
            title,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        )

        val subtitle = TextView(context).apply {
            text = "Protected by Mask App (by ${AppUpdateManager.DEVELOPER_NAME}).\nVerify with Fingerprint, Face Unlock, or Master PIN to continue."
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
        }
        root.addView(
            subtitle,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(32) }
        )

        val unlockButton = Button(context).apply {
            text = "Unlock with Biometrics or PIN"
            isAllCaps = false
            setTextColor(Color.parseColor("#003827"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(24), dp(14), dp(24), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#10E5A5"))
                cornerRadius = dp(16).toFloat()
            }
            setOnClickListener {
                LockOverlayActivity.launch(
                    context = context,
                    targetPackage = targetPackage,
                    targetAppName = targetAppName,
                    isPreview = false
                )
            }
        }
        root.addView(
            unlockButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        )

        val homeButton = Button(context).apply {
            text = "Return to Home"
            isAllCaps = false
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(24), dp(12), dp(24), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#151C27"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#2D3B4F"))
            }
            setOnClickListener {
                dismissInternal()
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                try {
                    context.startActivity(homeIntent)
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }
        root.addView(
            homeButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        return root
    }
}
