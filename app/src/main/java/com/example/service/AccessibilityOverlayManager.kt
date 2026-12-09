package com.example.service

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.data.NavMaskStyle

/**
 * Manages TYPE_ACCESSIBILITY_OVERLAY windows for:
 * 1. Zero-flash nav-bar Reels/Video tab masking (touch-absorbing within exact Rect bounds)
 * 2. Brief full-screen themed curtain during Instagram Following auto-pivot
 * 3. Non-touchable inline card shield overlays over blocked homepage Reels
 */
class AccessibilityOverlayManager(
    private val context: Context,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var navMaskView: View? = null
    private var navMaskRect: Rect? = null
    private var navMaskStyleApplied: NavMaskStyle? = null
    private var navMaskLabelApplied: String? = null
    private var navMaskDarkApplied: Boolean? = null

    private var pivotCurtainView: View? = null

    private var cardShieldView: View? = null
    private var cardShieldRect: Rect? = null

    private fun isSystemDarkTheme(): Boolean {
        val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return nightMask == Configuration.UI_MODE_NIGHT_YES
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics,
        ).toInt()

    fun showOrUpdateNavMask(
        rect: Rect,
        style: NavMaskStyle,
        pillLabel: String,
        onPivotTap: () -> Unit,
        onDeadZoneTap: () -> Unit,
    ) {
        if (rect.width() <= 0 || rect.height() <= 0) {
            hideNavMask()
            return
        }

        val isDark = isSystemDarkTheme()
        val sameConfig = navMaskView != null &&
            navMaskRect == rect &&
            navMaskStyleApplied == style &&
            navMaskLabelApplied == pillLabel &&
            navMaskDarkApplied == isDark
        if (sameConfig) return

        // Always update params or recreate cleanly when theme/style changes
        hideNavMask()

        val container = FrameLayout(context).apply {
            val barBgColor = if (isDark) Color.parseColor("#000000") else Color.parseColor("#FFFFFF")
            setBackgroundColor(barBgColor)
            isClickable = true
            isFocusable = false
            setOnClickListener {
                if (style == NavMaskStyle.REPURPOSE_PILL) {
                    onPivotTap()
                } else {
                    onDeadZoneTap()
                }
            }
        }

        if (style == NavMaskStyle.REPURPOSE_PILL) {
            val pill = TextView(context).apply {
                text = pillLabel
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(
                    if (isDark) Color.parseColor("#34D399") else Color.parseColor("#047857"),
                )
                setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999f).toFloat()
                    setColor(
                        if (isDark) Color.parseColor("#0D3B2E") else Color.parseColor("#D1FAE5"),
                    )
                    setStroke(
                        dp(1f),
                        if (isDark) Color.parseColor("#34D399") else Color.parseColor("#059669"),
                    )
                }
            }
            val pillParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            )
            container.addView(pill, pillParams)
        }

        // FLAG_NOT_FOCUSABLE WITHOUT FLAG_NOT_TOUCHABLE so taps are absorbed strictly inside rect
        val params = WindowManager.LayoutParams(
            rect.width(),
            rect.height(),
            rect.left,
            rect.top,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        runCatching {
            windowManager.addView(container, params)
            navMaskView = container
            navMaskRect = Rect(rect)
            navMaskStyleApplied = style
            navMaskLabelApplied = pillLabel
            navMaskDarkApplied = isDark
        }
    }

    fun hideNavMask() {
        navMaskView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        navMaskView = null
        navMaskRect = null
        navMaskStyleApplied = null
        navMaskLabelApplied = null
        navMaskDarkApplied = null
    }

    fun showPivotCurtain() {
        if (pivotCurtainView != null) return
        val isDark = isSystemDarkTheme()

        val root = FrameLayout(context).apply {
            setBackgroundColor(
                if (isDark) Color.parseColor("#FA0B0E14") else Color.parseColor("#FAF8FAFC"),
            )
        }

        val label = TextView(context).apply {
            text = context.getString(R.string.overlay_curtain_switching)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(
                if (isDark) Color.parseColor("#A7F3D0") else Color.parseColor("#065F46"),
            )
        }
        root.addView(
            label,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )

        runCatching {
            windowManager.addView(root, params)
            pivotCurtainView = root
        }
    }

    fun hidePivotCurtain() {
        pivotCurtainView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        pivotCurtainView = null
    }

    fun showCardShield(rect: Rect, reason: String) {
        if (rect.width() <= 0 || rect.height() <= 0) {
            hideCardShield()
            return
        }
        if (cardShieldView != null && cardShieldRect == rect) return

        hideCardShield()
        val isDark = isSystemDarkTheme()

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12f).toFloat()
                setColor(
                    if (isDark) Color.parseColor("#F50B0E14") else Color.parseColor("#F5F1F5F9"),
                )
                setStroke(
                    dp(1f),
                    if (isDark) Color.parseColor("#1F293D") else Color.parseColor("#CBD5E1"),
                )
            }
        }

        val title = TextView(context).apply {
            text = context.getString(R.string.overlay_card_shield_title)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(
                if (isDark) Color.parseColor("#34D399") else Color.parseColor("#047857"),
            )
        }
        val subtitle = TextView(context).apply {
            text = reason
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(
                if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569"),
            )
        }
        container.addView(title)
        container.addView(subtitle)

        // Non-touchable so the user can freely scroll past the shielded card
        val params = WindowManager.LayoutParams(
            rect.width(),
            rect.height(),
            rect.left,
            rect.top,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        runCatching {
            windowManager.addView(container, params)
            cardShieldView = container
            cardShieldRect = Rect(rect)
        }
    }

    fun hideCardShield() {
        cardShieldView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        cardShieldView = null
        cardShieldRect = null
    }

    fun removeAllOverlays() {
        hideNavMask()
        hidePivotCurtain()
        hideCardShield()
    }
}
