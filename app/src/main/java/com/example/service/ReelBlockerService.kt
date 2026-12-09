package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.SharedPreferences
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.FilterSettings
import com.example.data.FilterSettingsState
import com.example.data.InlineFilterAction
import com.example.data.SocialPlatform

/**
 * "Zero-Patch Native Illusion" AccessibilityService scoped strictly to
 * Instagram, Facebook, and Facebook Lite.
 */
class ReelBlockerService : AccessibilityService() {

    private lateinit var filterSettings: FilterSettings
    private lateinit var overlayManager: AccessibilityOverlayManager
    private lateinit var rawPrefs: SharedPreferences

    private val mainHandler = Handler(Looper.getMainLooper())
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        filterSettings.refreshFromPrefs()
        if (!filterSettings.state.value.masterProtectionEnabled) {
            overlayManager.removeAllOverlays()
        }
    }

    private var activePackage: String? = null
    private var hasAutoPivotedIgSession = false
    private var hasAutoPivotedFbSession = false
    private var isPivotingIg = false

    private var dmGraceExpiresAtMs = 0L
    private var lastSafetyNetActionMs = 0L
    private var lastInlineActionMs = 0L
    private var lastInspectorCaptureMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        filterSettings = FilterSettings(applicationContext)
        overlayManager = AccessibilityOverlayManager(this)
        rawPrefs = applicationContext.getSharedPreferences(FilterSettings.PREFS_NAME, MODE_PRIVATE)
        rawPrefs.registerOnSharedPreferenceChangeListener(prefsListener)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        val platform = platformForPackage(pkg)

        if (platform == null) {
            if (activePackage != null) {
                resetSessionState()
            }
            return
        }

        if (activePackage != pkg) {
            resetSessionState()
            activePackage = pkg
        }

        val settings = filterSettings.state.value
        val root = rootInActiveWindow ?: return
        val now = SystemClock.elapsedRealtime()

        // 5. Throttled Live UI Debug Inspector (every 1.5s)
        if (settings.liveInspectorEnabled &&
            now - lastInspectorCaptureMs >= FilterSettings.INSPECTOR_THROTTLE_MS
        ) {
            lastInspectorCaptureMs = now
            val snapshot = NodeTreeHeuristics.captureInspectorSnapshot(root, pkg)
            filterSettings.saveInspectorSnapshot(snapshot)
        }

        if (!settings.masterProtectionEnabled) {
            overlayManager.removeAllOverlays()
            return
        }

        val metrics = resources.displayMetrics
        val screenHeight = metrics.heightPixels
        val screenWidth = metrics.widthPixels

        // Track Instagram DM screens for the 12-second DM Grace Window
        if (platform == SocialPlatform.INSTAGRAM && NodeTreeHeuristics.isOnInstagramDmScreen(root)) {
            dmGraceExpiresAtMs = now + FilterSettings.DM_GRACE_WINDOW_MS
            overlayManager.hideCardShield()
        }

        // 1. Zero-Flash Reels / Video Nav-Bar Tab Masking
        updateNavTabMask(root, platform, settings, screenHeight, screenWidth)

        // 2. Auto-Pivot to Chronological Feeds (once per app session)
        handleSessionAutoPivot(root, platform, settings, screenHeight, screenWidth)

        // 3. Safety-Net Reels Blocking & DM Grace Window
        if (handleSafetyNet(root, platform, settings, screenHeight, now)) {
            return
        }

        // 4. Friend / Family / Community-Safe Homepage Filtering
        handleInlineHomepageFiltering(root, platform, settings, screenHeight, screenWidth, now)
    }

    private fun updateNavTabMask(
        root: AccessibilityNodeInfo,
        platform: SocialPlatform,
        settings: FilterSettingsState,
        screenHeight: Int,
        screenWidth: Int,
    ) {
        val shouldMask = when (platform) {
            SocialPlatform.INSTAGRAM -> settings.igMaskReelsTab
            SocialPlatform.FACEBOOK -> settings.fbMaskReelsTab
        }
        if (!shouldMask) {
            overlayManager.hideNavMask()
            return
        }

        val tabRect = NodeTreeHeuristics.findReelsNavTabRect(root, platform, screenHeight, screenWidth)
        if (tabRect == null) {
            overlayManager.hideNavMask()
            return
        }

        val pillLabel = when (platform) {
            SocialPlatform.INSTAGRAM -> getString(com.example.R.string.overlay_pill_friends)
            SocialPlatform.FACEBOOK -> getString(com.example.R.string.overlay_pill_feeds)
        }

        overlayManager.showOrUpdateNavMask(
            rect = tabRect,
            style = settings.navMaskStyle,
            pillLabel = pillLabel,
            onPivotTap = {
                when (platform) {
                    SocialPlatform.INSTAGRAM -> triggerInstagramFollowingPivot(screenWidth, screenHeight)
                    SocialPlatform.FACEBOOK -> triggerFacebookFeedsPivot(screenHeight)
                }
            },
            onDeadZoneTap = {
                filterSettings.incrementBlockedCount(1)
            },
        )
    }

    private fun handleSessionAutoPivot(
        root: AccessibilityNodeInfo,
        platform: SocialPlatform,
        settings: FilterSettingsState,
        screenHeight: Int,
        screenWidth: Int,
    ) {
        when (platform) {
            SocialPlatform.INSTAGRAM -> {
                if (!settings.igAutoPivotFollowing || hasAutoPivotedIgSession || isPivotingIg) return
                if (!NodeTreeHeuristics.isHomeTabSelected(root, platform, screenHeight)) return
                if (NodeTreeHeuristics.isOnInstagramFollowingFeed(root, screenHeight)) {
                    hasAutoPivotedIgSession = true
                    return
                }
                hasAutoPivotedIgSession = true
                triggerInstagramFollowingPivot(screenWidth, screenHeight)
            }

            SocialPlatform.FACEBOOK -> {
                if (!settings.fbAutoPivotFeeds || hasAutoPivotedFbSession) return
                hasAutoPivotedFbSession = true
                triggerFacebookFeedsPivot(screenHeight)
            }
        }
    }

    private fun triggerInstagramFollowingPivot(screenWidth: Int, screenHeight: Int) {
        if (isPivotingIg) return
        val root = rootInActiveWindow ?: return
        val logoNode = NodeTreeHeuristics.findInstagramTitleLogo(root, screenWidth, screenHeight)
            ?: return

        isPivotingIg = true
        overlayManager.showPivotCurtain()

        val clickedLogo = logoNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (!clickedLogo) {
            overlayManager.hidePivotCurtain()
            isPivotingIg = false
            return
        }

        // Wait ~210 ms for Instagram's top-left Following dropdown to appear, then click "Following"
        mainHandler.postDelayed({
            val dropdownRoot = rootInActiveWindow
            val followingNode = NodeTreeHeuristics.findFollowingDropdownOption(dropdownRoot)
            followingNode?.performAction(AccessibilityNodeInfo.ACTION_CLICK)

            mainHandler.postDelayed({
                overlayManager.hidePivotCurtain()
                isPivotingIg = false
            }, 140L)
        }, IG_PIVOT_DROPDOWN_DELAY_MS)
    }

    private fun triggerFacebookFeedsPivot(screenHeight: Int) {
        val root = rootInActiveWindow ?: return
        val feedsTab = NodeTreeHeuristics.findTabToClick(
            root = root,
            labels = listOf("feeds"),
            idHints = listOf("feeds_tab"),
            screenHeight = screenHeight,
        )
        feedsTab?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun handleSafetyNet(
        root: AccessibilityNodeInfo,
        platform: SocialPlatform,
        settings: FilterSettingsState,
        screenHeight: Int,
        now: Long,
    ): Boolean {
        val triggerReason = NodeTreeHeuristics.detectSafetyNetTrigger(root, platform, settings, screenHeight)
            ?: return false

        // Respect 12-second DM Grace Window for Instagram Reels opened from friend chats
        if (platform == SocialPlatform.INSTAGRAM &&
            settings.igAllowReelsFromDms &&
            triggerReason.contains("Reels", ignoreCase = true) &&
            now <= dmGraceExpiresAtMs
        ) {
            return false
        }

        if (now - lastSafetyNetActionMs < settings.actionCooldownMs.toLong()) {
            return true
        }
        lastSafetyNetActionMs = now
        filterSettings.incrementBlockedCount(1)
        overlayManager.hideCardShield()

        val exitTab = when (platform) {
            SocialPlatform.INSTAGRAM -> NodeTreeHeuristics.findTabToClick(
                root = root,
                labels = listOf("home"),
                idHints = listOf("feed_tab"),
                screenHeight = screenHeight,
            )

            SocialPlatform.FACEBOOK -> NodeTreeHeuristics.findTabToClick(
                root = root,
                labels = listOf("feeds", "home"),
                idHints = listOf("feeds_tab", "feed_tab"),
                screenHeight = screenHeight,
            )
        }

        val clickedExit = exitTab?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        if (!clickedExit) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
        return true
    }

    private fun handleInlineHomepageFiltering(
        root: AccessibilityNodeInfo,
        platform: SocialPlatform,
        settings: FilterSettingsState,
        screenHeight: Int,
        screenWidth: Int,
        now: Long,
    ) {
        val shouldScan = when (platform) {
            SocialPlatform.INSTAGRAM -> settings.igBlockNonFriendHomeReels || settings.igHideAllHomeReels
            SocialPlatform.FACEBOOK -> settings.fbRemoveHomeReelsShelves || settings.fbFilterNonFriendSuggestedReels
        }
        if (!shouldScan) {
            overlayManager.hideCardShield()
            return
        }

        val blockedCard = NodeTreeHeuristics.findBlockedInlineCard(
            root = root,
            platform = platform,
            settings = settings,
            screenHeight = screenHeight,
            screenWidth = screenWidth,
        )

        if (blockedCard == null) {
            overlayManager.hideCardShield()
            return
        }

        when (settings.inlineFilterAction) {
            InlineFilterAction.OVERLAY_SHIELD -> {
                overlayManager.showCardShield(blockedCard.bounds, blockedCard.reason)
                if (now - lastInlineActionMs >= settings.actionCooldownMs.toLong()) {
                    lastInlineActionMs = now
                    filterSettings.incrementBlockedCount(1)
                }
            }

            InlineFilterAction.AUTO_SCROLL_PAST -> {
                overlayManager.hideCardShield()
                if (now - lastInlineActionMs < settings.actionCooldownMs.toLong()) return
                lastInlineActionMs = now
                filterSettings.incrementBlockedCount(1)
                dispatchUpwardSwipe(blockedCard.bounds, screenWidth, screenHeight)
            }

            InlineFilterAction.BACK_OUT -> {
                overlayManager.hideCardShield()
                if (now - lastInlineActionMs < settings.actionCooldownMs.toLong()) return
                lastInlineActionMs = now
                filterSettings.incrementBlockedCount(1)
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
        }
    }

    private fun dispatchUpwardSwipe(
        cardBounds: Rect,
        screenWidth: Int,
        screenHeight: Int,
    ) {
        val x = (screenWidth * 0.5f).coerceIn(100f, (screenWidth - 100).toFloat())
        val startY = (screenHeight * 0.72f).coerceAtMost(cardBounds.bottom.toFloat().coerceAtLeast(screenHeight * 0.55f))
        val swipeDistance = cardBounds.height().toFloat().coerceIn(screenHeight * 0.35f, screenHeight * 0.62f)
        val endY = (startY - swipeDistance).coerceAtLeast(screenHeight * 0.14f)

        val swipePath = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val stroke = GestureDescription.StrokeDescription(swipePath, 0L, 210L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    private fun resetSessionState() {
        activePackage = null
        hasAutoPivotedIgSession = false
        hasAutoPivotedFbSession = false
        isPivotingIg = false
        mainHandler.removeCallbacksAndMessages(null)
        if (::overlayManager.isInitialized) {
            overlayManager.removeAllOverlays()
        }
    }

    override fun onInterrupt() {
        resetSessionState()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::rawPrefs.isInitialized) {
            rawPrefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        }
        resetSessionState()
    }

    companion object {
        const val PKG_INSTAGRAM = "com.instagram.android"
        const val PKG_FACEBOOK = "com.facebook.katana"
        const val PKG_FACEBOOK_LITE = "com.facebook.lite"
        private const val IG_PIVOT_DROPDOWN_DELAY_MS = 210L

        fun platformForPackage(packageName: String): SocialPlatform? = when (packageName) {
            PKG_INSTAGRAM -> SocialPlatform.INSTAGRAM
            PKG_FACEBOOK, PKG_FACEBOOK_LITE -> SocialPlatform.FACEBOOK
            else -> null
        }
    }
}
