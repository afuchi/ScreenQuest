package com.screenquest.app.device

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.content.Intent
import android.content.Context
import java.time.LocalDate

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
                if (isScreenInteractive()) {
                    chargeElapsedTime()
                    if (remainingMinutes() <= 0) showBlockedOverlay() else hideBlockedOverlay()
                } else {
                    lastChargeAt = android.os.SystemClock.elapsedRealtime()
                    hideBlockedOverlay()
                }
                handler.postDelayed(this, TICK_MS)
            } else {
                lastChargeAt = 0L
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        foregroundPackage = null
        lastChargeAt = 0L
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName == foregroundPackage) return
        chargeElapsedTime()
        handler.removeCallbacks(tick)
        foregroundPackage = packageName
        hideBlockedOverlay()
        if (isRestricted(packageName)) {
            lastChargeAt = android.os.SystemClock.elapsedRealtime()
            handler.postDelayed(tick, TICK_MS)
            if (remainingMinutes() <= 0) showBlockedOverlay()
        } else {
            lastChargeAt = 0L
        }
    }

    override fun onInterrupt() {
        handler.removeCallbacks(tick)
        foregroundPackage = null
        lastChargeAt = 0L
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

    private fun isScreenInteractive(): Boolean {
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        return powerManager.isInteractive
    }

    private fun remainingMinutes(): Int {
        ensureDailyReset()
        return getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE).getInt(KEY_BALANCE, 0)
    }

    private fun ensureDailyReset() {
        val prefs = getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now().toString()
        val previousDay = prefs.getString(KEY_DAY, null)
        if (previousDay != null && previousDay != today) {
            prefs.edit()
                .putString(KEY_DAY, today)
                .putInt(KEY_BALANCE, 0)
                .putInt(KEY_SPENT, 0)
                .putLong(KEY_REMAINDER_MS, 0L)
                .putString(KEY_MISSIONS, "0,0,0,0,0")
                .apply()
        }
    }

    private fun chargeElapsedTime() {
        ensureDailyReset()
        if (lastChargeAt == 0L) return
        val now = android.os.SystemClock.elapsedRealtime()
        val prefs = getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
        val balance = prefs.getInt(KEY_BALANCE, 0)
        if (balance <= 0) {
            prefs.edit().putLong(KEY_REMAINDER_MS, 0L).apply()
            lastChargeAt = now
            return
        }

        val accumulated = (now - lastChargeAt) + prefs.getLong(KEY_REMAINDER_MS, 0L)
        val elapsedMinutes = (accumulated / MINUTE_MS).toInt()
        val remainder = accumulated % MINUTE_MS
        if (elapsedMinutes <= 0) {
            prefs.edit().putLong(KEY_REMAINDER_MS, remainder).apply()
            lastChargeAt = now
            return
        }

        val charged = minOf(balance, elapsedMinutes)
        prefs.edit()
            .putInt(KEY_BALANCE, balance - charged)
            .putInt(KEY_SPENT, prefs.getInt(KEY_SPENT, 0) + charged)
            .putLong(KEY_REMAINDER_MS, if (charged == balance) 0L else remainder)
            .apply()
        lastChargeAt = now
    }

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
        private const val KEY_DAY = "day"
        private const val KEY_MISSIONS = "missions"
        private const val KEY_REMAINDER_MS = "sub_minute_ms"
        private const val MINUTE_MS = 60_000L
        private const val TICK_MS = 5_000L
    }
}
