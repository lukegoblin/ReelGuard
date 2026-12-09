package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import com.example.data.NavMaskStyle
import com.example.data.SocialPlatform

/**
 * Zero-flicker TYPE_ACCESSIBILITY_OVERLAY manager.
 *
 * Uses in-place WindowManager.updateViewLayout() when bounds shift, clamps all
 * overlay bounds strictly to the screen, and consumes all touch/long-press gestures
 * inside the masked Reels tab slot.
 */
class AccessibilityOverlayManager(
    private val context: Context,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var navMaskView: View? = null
    private var navMaskParams: WindowManager.LayoutParams? = null
    private var navMaskRect: Rect? = null
    private var navMaskStyleApplied: NavMaskStyle? = null
    private var navMaskLabelApplied: String? = null
    private var navMaskDarkApplied: Boolean? = null
    private var navMaskPlatformApplied: SocialPlatform? = null

    private var cardShieldView: View? = null
    private var cardShieldParams: WindowManager.LayoutParams? = null
    private var cardShieldRect: Rect? = null
    private var cardShieldDarkApplied: Boolean? = null

    fun hasAnyOverlayVisible(): Boolean = navMaskView != null || cardShieldView != null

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

    private fun navBarColor(platform: SocialPlatform, isDark: Boolean): Int {
        if (!isDark) return Color.WHITE
        return when (platform) {
            SocialPlatform.INSTAGRAM -> Color.BLACK
            SocialPlatform.FACEBOOK -> Color.parseColor("#242526")
        }
    }

    private fun clampToScreen(raw: Rect): Rect {
        val dm = context.resources.displayMetrics
        val left = raw.left.coerceIn(0, dm.widthPixels)
        val top = raw.top.coerceIn(0, dm.heightPixels)
        val right = raw.right.coerceIn(left, dm.widthPixels)
        val bottom = raw.bottom.coerceIn(top, dm.heightPixels)
        return Rect(left, top, right, bottom)
    }

    @SuppressLint("ClickableViewAccessibility")
    fun showOrUpdateNavMask(
        rect: Rect,
        platform: SocialPlatform,
        style: NavMaskStyle,
        pillLabel: String,
        onPivotTap: () -> Unit,
        onDeadZoneTap: () -> Unit,
    ) {
        val clamped = clampToScreen(rect)
        if (clamped.width() <= 0 || clamped.height() <= 0) {
            hideNavMask()
            return
        }

        val isDark = isSystemDarkTheme()
        val existingView = navMaskView
        val existingParams = navMaskParams

        val canReuseView = existingView != null &&
            existingParams != null &&
            navMaskStyleApplied == style &&
            navMaskLabelApplied == pillLabel &&
            navMaskDarkApplied == isDark &&
            navMaskPlatformApplied == platform

        if (canReuseView) {
            if (navMaskRect == clamped) return
            existingParams.x = clamped.left
            existingParams.y = clamped.top
            existingParams.width = clamped.width()
            existingParams.height = clamped.height()
            runCatching {
                windowManager.updateViewLayout(existingView, existingParams)
                navMaskRect = Rect(clamped)
            }
            return
        }

        hideNavMask()

        val container = FrameLayout(context).apply {
            setBackgroundColor(navBarColor(platform, isDark))
            isClickable = true
            isFocusable = false
            isLongClickable = true
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    if (style == NavMaskStyle.REPURPOSE_PILL) {
                        onPivotTap()
                    } else {
                        onDeadZoneTap()
                    }
                }
                // Swallow DOWN/MOVE/UP/LONG_PRESS so nothing leaks to the Reels tab underneath
                true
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
            container.addView(
                pill,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                ),
            )
        }

        // FLAG_NOT_FOCUSABLE WITHOUT FLAG_NOT_TOUCHABLE absorbs taps strictly inside clamped bounds
        val params = WindowManager.LayoutParams(
            clamped.width(),
            clamped.height(),
            clamped.left,
            clamped.top,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        runCatching {
            windowManager.addView(container, params)
            navMaskView = container
            navMaskParams = params
            navMaskRect = Rect(clamped)
            navMaskStyleApplied = style
            navMaskLabelApplied = pillLabel
            navMaskDarkApplied = isDark
            navMaskPlatformApplied = platform
        }
    }

    fun hideNavMask() {
        navMaskView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        navMaskView = null
        navMaskParams = null
        navMaskRect = null
        navMaskStyleApplied = null
        navMaskLabelApplied = null
        navMaskDarkApplied = null
        navMaskPlatformApplied = null
    }

    fun showCardShield(rect: Rect) {
        val clamped = clampToScreen(rect)
        if (clamped.width() <= 0 || clamped.height() <= 0) {
            hideCardShield()
            return
        }
        val isDark = isSystemDarkTheme()
        val existingView = cardShieldView
        val existingParams = cardShieldParams

        if (existingView != null && existingParams != null && cardShieldDarkApplied == isDark) {
            if (cardShieldRect == clamped) return
            existingParams.x = clamped.left
            existingParams.y = clamped.top
            existingParams.width = clamped.width()
            existingParams.height = clamped.height()
            runCatching {
                windowManager.updateViewLayout(existingView, existingParams)
                cardShieldRect = Rect(clamped)
            }
            return
        }

        hideCardShield()

        val veil = View(context).apply {
            setBackgroundColor(
                if (isDark) Color.BLACK else Color.WHITE,
            )
        }

        val params = WindowManager.LayoutParams(
            clamped.width(),
            clamped.height(),
            clamped.left,
            clamped.top,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        runCatching {
            windowManager.addView(veil, params)
            cardShieldView = veil
            cardShieldParams = params
            cardShieldRect = Rect(clamped)
            cardShieldDarkApplied = isDark
        }
    }

    fun hideCardShield() {
        cardShieldView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        cardShieldView = null
        cardShieldParams = null
        cardShieldRect = null
        cardShieldDarkApplied = null
    }

    fun removeAllOverlays() {
        hideNavMask()
        hideCardShield()
    }
}
