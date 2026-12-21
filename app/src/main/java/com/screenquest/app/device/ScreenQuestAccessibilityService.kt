package com.screenquest.app.device

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.content.Intent
import android.content.Context
import com.screenquest.app.MainActivity

/**
 * Optional app gate. It only observes foreground package transitions, never view text
 * or typed content. Parents explicitly enable this service in Android settings.
 */
class ScreenQuestAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var foregroundPackage: String? = null
    private var blockedOverlay: LinearLayout? = null
    private var lastChargeAt = 0L
    private val tick = object : Runnable {
        override fun run() {
            val packageName = foregroundPackage
            if (packageName != null && isRestricted(packageName)) {
                val prefs = getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
                val balance = prefs.getInt(KEY_BALANCE, 0)
                if (balance > 0) {
                    prefs.edit()
                        .putInt(KEY_BALANCE, balance - 1)
                        .putInt(KEY_SPENT, prefs.getInt(KEY_SPENT, 0) + 1)
                        .apply()
                }
                if (prefs.getInt(KEY_BALANCE, 0) <= 0) showBlockedOverlay() else hideBlockedOverlay()
            }
            lastChargeAt = android.os.SystemClock.elapsedRealtime()
            handler.postDelayed(this, MINUTE_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        lastChargeAt = android.os.SystemClock.elapsedRealtime()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName == foregroundPackage) return
        handler.removeCallbacks(tick)
        foregroundPackage = packageName
        hideBlockedOverlay()
        if (isRestricted(packageName)) {
            lastChargeAt = android.os.SystemClock.elapsedRealtime()
            handler.postDelayed(tick, MINUTE_MS)
            if (remainingMinutes() <= 0) showBlockedOverlay()
        }
    }

    override fun onInterrupt() {
        handler.removeCallbacks(tick)
        hideBlockedOverlay()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        hideBlockedOverlay()
        super.onDestroy()
    }

    private fun isRestricted(packageName: String): Boolean {
        if (packageName == applicationContext.packageName) return false
        val prefs = getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
        val selected = prefs.getStringSet(KEY_RESTRICTED_PACKAGES, emptySet()) ?: emptySet()
        return packageName in selected
    }

    private fun remainingMinutes(): Int =
        getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE).getInt(KEY_BALANCE, 0)

    private fun showBlockedOverlay() {
        if (blockedOverlay != null) return
        val manager = getSystemService(WINDOW_SERVICE) as WindowManager
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setBackgroundColor(Color.rgb(10, 14, 28))
            isClickable = true
            isFocusable = false
        }
        val title = TextView(this).apply {
            text = "Time for a break"
            setTextColor(Color.WHITE)
            textSize = 27f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val message = TextView(this).apply {
            text = "Your ScreenQuest minutes are used up for today. Finish another mission or ask a parent for bonus time."
            setTextColor(Color.rgb(190, 199, 220))
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 28)
        }
        val openApp = Button(this).apply {
            text = "Open ScreenQuest"
            setOnClickListener {
                val launch = packageManager.getLaunchIntentForPackage(applicationContext.packageName)
                launch?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                if (launch != null) startActivity(launch)
            }
        }
        panel.addView(title)
        panel.addView(message)
        panel.addView(openApp)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }
        try {
            manager.addView(panel, params)
            blockedOverlay = panel
        } catch (_: Exception) {
            blockedOverlay = null
        }
    }

    private fun hideBlockedOverlay() {
        val panel = blockedOverlay ?: return
        val manager = getSystemService(WINDOW_SERVICE) as WindowManager
        try { manager.removeView(panel) } catch (_: Exception) { }
        blockedOverlay = null
    }

    companion object {
        const val STATE_PREFS = "screenquest_state"
        const val KEY_BALANCE = "balance"
        const val KEY_SPENT = "spent"
        const val KEY_RESTRICTED_PACKAGES = "restricted_packages"
        private const val MINUTE_MS = 60_000L
    }
}
