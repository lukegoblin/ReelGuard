package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import com.example.data.FilterSettings
import com.example.data.FilterSettingsState
import com.example.data.InlineFilterAction
import com.example.data.SocialPlatform

/**
 * Low-latency, zero-popup "Native Illusion" AccessibilityService strictly scoped to
 * Instagram, Facebook, and Facebook Lite.
 *
 * Includes a lightweight foreground watchdog (active only while an overlay is shown),
 * IME keyboard detection, screen-off cleanup, DM Reel session latch, and swipe loop guards.
 */
class ReelBlockerService : AccessibilityService() {

    private lateinit var filterSettings: FilterSettings
    private lateinit var overlayManager: AccessibilityOverlayManager
    private lateinit var rawPrefs: SharedPreferences

    private val mainHandler = Handler(Looper.getMainLooper())
    private val cachedNavTabRects = mutableMapOf<String, Rect>()

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        filterSettings.refreshFromPrefs()
        if (!filterSettings.state.value.masterProtectionEnabled) {
            overlayManager.removeAllOverlays()
            stopForegroundWatchdog()
        }
    }

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                resetSessionState()
            }
        }
    }
    private var receiverRegistered = false

    private var activePackage: String? = null
    private var hasAutoPivotedIgSession = false
    private var hasAutoPivotedFbSession = false
    private var isPivotingIg = false
    private var isGestureInFlight = false
    private var watchdogRunning = false

    // DM Grace Window & session latch (lets a friend's shared DM Reel finish without cutting off at 12s)
    private var dmGraceExpiresAtMs = 0L
    private var dmReelPlaybackAllowed = false

    // Timing & swipe loop protection
    private var lastSafetyNetActionMs = 0L
    private var lastInlineActionMs = 0L
    private var lastInspectorCaptureMs = 0L
    private var lastUserScrollEventMs = 0L
    private var lastOurGestureEndMs = 0L
    private var consecutiveAutoSwipes = 0

    /**
     * Because accessibility_service_config.xml is strictly scoped to Instagram/Facebook packages,
     * Android does not deliver AccessibilityEvents when the user switches to the Home screen,
     * another app, or pulls down the notification shade. This lightweight watchdog runs ONLY
     * while an overlay is visible so overlays are instantly cleared the moment the user leaves.
     */
    private val foregroundWatchdog = object : Runnable {
        override fun run() {
            if (!::overlayManager.isInitialized || !overlayManager.hasAnyOverlayVisible()) {
                watchdogRunning = false
                return
            }
            val currentPkg = rootInActiveWindow?.packageName?.toString()
            if (currentPkg == null || platformForPackage(currentPkg) == null || isKeyboardOpen()) {
                if (currentPkg == null || platformForPackage(currentPkg) == null) {
                    resetSessionState()
                } else {
                    overlayManager.removeAllOverlays()
                    watchdogRunning = false
                }
                return
            }
            mainHandler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    private fun ensureForegroundWatchdogRunning() {
        if (!watchdogRunning && ::overlayManager.isInitialized && overlayManager.hasAnyOverlayVisible()) {
            watchdogRunning = true
            mainHandler.postDelayed(foregroundWatchdog, WATCHDOG_INTERVAL_MS)
        }
    }

    private fun stopForegroundWatchdog() {
        watchdogRunning = false
        mainHandler.removeCallbacks(foregroundWatchdog)
    }

    private fun isKeyboardOpen(): Boolean {
        val activeWindows = runCatching { windows }.getOrNull() ?: return false
        return activeWindows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        filterSettings = FilterSettings(applicationContext)
        overlayManager = AccessibilityOverlayManager(this)
        rawPrefs = applicationContext.getSharedPreferences(FilterSettings.PREFS_NAME, MODE_PRIVATE)
        rawPrefs.registerOnSharedPreferenceChangeListener(prefsListener)

        if (!receiverRegistered) {
            val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
            ContextCompat.registerReceiver(
                this,
                screenStateReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true
        }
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

        // Track user-initiated scrolls so we never fight the user's thumb mid-drag
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED &&
            !isGestureInFlight &&
            now - lastOurGestureEndMs > 280L
        ) {
            lastUserScrollEventMs = now
            consecutiveAutoSwipes = 0
            // If user scrolls to a new Reel inside a DM-opened Reels player after the 12s grace window,
            // revoke the DM playback latch so doomscrolling from DMs is still blocked!
            if (dmReelPlaybackAllowed && now > dmGraceExpiresAtMs) {
                dmReelPlaybackAllowed = false
            }
        }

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
            stopForegroundWatchdog()
            return
        }

        // Never draw overlays or auto-scroll while keyboard is open
        if (isKeyboardOpen()) {
            overlayManager.removeAllOverlays()
            stopForegroundWatchdog()
            return
        }

        val metrics = resources.displayMetrics
        val screenHeight = metrics.heightPixels
        val screenWidth = metrics.widthPixels

        // Track Instagram DM screens for the 12-second DM Grace Window
        if (platform == SocialPlatform.INSTAGRAM && NodeTreeHeuristics.isOnInstagramDmScreen(root)) {
            dmGraceExpiresAtMs = now + FilterSettings.DM_GRACE_WINDOW_MS
            dmReelPlaybackAllowed = false
            overlayManager.removeAllOverlays()
            stopForegroundWatchdog()
            return
        }

        // Never interfere with Stories viewer, Comments sheet, Share sheet, or Camera
        if (NodeTreeHeuristics.isBlockingModalOrStoryOpen(root, platform)) {
            overlayManager.removeAllOverlays()
            stopForegroundWatchdog()
            return
        }

        // 1. Safety-Net First: Immediately exit fullscreen Reels or selected Reels/Explore tab
        if (handleSafetyNet(root, platform, settings, screenHeight, now)) {
            return
        }

        // We are not in fullscreen Reels -> clear DM playback latch
        dmReelPlaybackAllowed = false

        // 2. Zero-Flash Reels / Video Nav-Bar Tab Masking (blank dead zone by default)
        updateNavTabMask(root, pkg, platform, settings, screenHeight, screenWidth)

        // 3. Silent Auto-Pivot to Chronological Feeds (once per app session)
        handleSessionAutoPivot(root, platform, settings, screenHeight, screenWidth)

        // 4. Homepage Reels Filtering (strictly gated to Home/Feeds tab so Profiles & Activity are never swiped!)
        if (NodeTreeHeuristics.isHomeTabSelected(root, platform, screenHeight)) {
            handleInlineHomepageFiltering(root, platform, settings, screenHeight, screenWidth, now)
        } else {
            overlayManager.hideCardShield()
        }

        if (overlayManager.hasAnyOverlayVisible()) {
            ensureForegroundWatchdogRunning()
        } else {
            stopForegroundWatchdog()
        }
    }

    private fun updateNavTabMask(
        root: AccessibilityNodeInfo,
        pkg: String,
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

        val liveRect = NodeTreeHeuristics.findReelsNavTabRect(root, platform, screenHeight, screenWidth)
        val effectiveRect = if (liveRect != null) {
            cachedNavTabRects[pkg] = Rect(liveRect)
            liveRect
        } else if (NodeTreeHeuristics.hasNavBarVisible(root, platform, screenHeight)) {
            cachedNavTabRects[pkg]
        } else {
            null
        }

        if (effectiveRect == null) {
            overlayManager.hideNavMask()
            return
        }

        val pillLabel = when (platform) {
            SocialPlatform.INSTAGRAM -> getString(com.example.R.string.overlay_pill_friends)
            SocialPlatform.FACEBOOK -> getString(com.example.R.string.overlay_pill_feeds)
        }

        overlayManager.showOrUpdateNavMask(
            rect = effectiveRect,
            platform = platform,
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
                if (triggerInstagramFollowingPivot(screenWidth, screenHeight)) {
                    hasAutoPivotedIgSession = true
                }
            }

            SocialPlatform.FACEBOOK -> {
                if (!settings.fbAutoPivotFeeds || hasAutoPivotedFbSession) return
                if (triggerFacebookFeedsPivot(screenHeight)) {
                    hasAutoPivotedFbSession = true
                }
            }
        }
    }

    private fun triggerInstagramFollowingPivot(screenWidth: Int, screenHeight: Int): Boolean {
        if (isPivotingIg) return false
        val root = rootInActiveWindow ?: return false
        val logoNode = NodeTreeHeuristics.findInstagramTitleLogo(root, screenWidth, screenHeight)
            ?: return false

        val clickedLogo = logoNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (!clickedLogo) return false

        isPivotingIg = true
        mainHandler.postDelayed({
            val firstTry = NodeTreeHeuristics.findFollowingDropdownOption(
                rootInActiveWindow,
                screenWidth,
                screenHeight,
            )
            if (firstTry?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) {
                isPivotingIg = false
            } else {
                mainHandler.postDelayed({
                    NodeTreeHeuristics.findFollowingDropdownOption(
                        rootInActiveWindow,
                        screenWidth,
                        screenHeight,
                    )?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    isPivotingIg = false
                }, IG_PIVOT_RETRY_DELAY_MS)
            }
        }, IG_PIVOT_DROPDOWN_DELAY_MS)
        return true
    }

    private fun triggerFacebookFeedsPivot(screenHeight: Int): Boolean {
        val root = rootInActiveWindow ?: return false
        val feedsTab = NodeTreeHeuristics.findTabToClick(
            root = root,
            labels = listOf("feeds"),
            idHints = listOf("feeds_tab"),
            screenHeight = screenHeight,
        ) ?: return false
        return feedsTab.performAction(AccessibilityNodeInfo.ACTION_CLICK)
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

        // Respect 12-second DM Grace Window + session playback latch for Instagram Reels opened from DMs
        if (platform == SocialPlatform.INSTAGRAM &&
            settings.igAllowReelsFromDms &&
            triggerReason.contains("Reels", ignoreCase = true)
        ) {
            if (now <= dmGraceExpiresAtMs) {
                dmReelPlaybackAllowed = true
            }
            if (dmReelPlaybackAllowed) {
                overlayManager.removeAllOverlays()
                stopForegroundWatchdog()
                return true
            }
        }

        if (now - lastSafetyNetActionMs < SAFETY_NET_MIN_DEBOUNCE_MS) {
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
            consecutiveAutoSwipes = 0
            return
        }

        when (settings.inlineFilterAction) {
            InlineFilterAction.AUTO_SCROLL_PAST -> {
                overlayManager.hideCardShield()
                if (isGestureInFlight) return

                // Wait briefly after user finger scrolls so we never fight an active thumb drag
                if (now - lastUserScrollEventMs < USER_SCROLL_SETTLE_MS) return

                // Only auto-swipe once the card occupies meaningful viewport area (or is a Reels shelf)
                val minVisibleTrigger = (screenHeight * 0.25f).toInt()
                if (!blockedCard.isShelf && blockedCard.visibleHeight < minVisibleTrigger) return

                // Circuit breaker: prevent infinite swipe loops if a Reel is at the very bottom of feed
                if (consecutiveAutoSwipes >= MAX_CONSECUTIVE_AUTO_SWIPES) {
                    if (now - lastInlineActionMs < SWIPE_BREAKER_RESET_MS) return
                    consecutiveAutoSwipes = 0
                }

                if (now - lastInlineActionMs < settings.actionCooldownMs.toLong()) return
                lastInlineActionMs = now
                consecutiveAutoSwipes++
                filterSettings.incrementBlockedCount(1)
                scrollPastBlockedCard(blockedCard, screenWidth, screenHeight)
            }

            InlineFilterAction.OVERLAY_SHIELD -> {
                overlayManager.showCardShield(blockedCard.bounds)
                if (now - lastInlineActionMs >= settings.actionCooldownMs.toLong()) {
                    lastInlineActionMs = now
                    filterSettings.incrementBlockedCount(1)
                }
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

    private fun scrollPastBlockedCard(
        card: BlockedCardMatch,
        screenWidth: Int,
        screenHeight: Int,
    ) {
        val x = (screenWidth * 0.5f).coerceIn(100f, (screenWidth - 100).toFloat())
        val startY = (screenHeight * 0.78f).coerceAtMost(
            card.bounds.bottom.toFloat().coerceAtLeast(screenHeight * 0.62f),
        )
        val distance = (card.bounds.height() * 0.95f)
            .coerceIn(screenHeight * 0.48f, screenHeight * 0.68f)
        val endY = (startY - distance).coerceAtLeast(screenHeight * 0.12f)

        val swipePath = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val stroke = GestureDescription.StrokeDescription(swipePath, 0L, FAST_SWIPE_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        isGestureInFlight = true
        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    isGestureInFlight = false
                    lastOurGestureEndMs = SystemClock.elapsedRealtime()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    isGestureInFlight = false
                    lastOurGestureEndMs = SystemClock.elapsedRealtime()
                }
            },
            mainHandler,
        )

        if (!dispatched) {
            isGestureInFlight = false
            lastOurGestureEndMs = SystemClock.elapsedRealtime()
            card.scrollableAncestor?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        }
    }

    private fun resetSessionState() {
        activePackage = null
        hasAutoPivotedIgSession = false
        hasAutoPivotedFbSession = false
        isPivotingIg = false
        isGestureInFlight = false
        dmReelPlaybackAllowed = false
        consecutiveAutoSwipes = 0
        stopForegroundWatchdog()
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
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenStateReceiver) }
            receiverRegistered = false
        }
        resetSessionState()
    }

    companion object {
        const val PKG_INSTAGRAM = "com.instagram.android"
        const val PKG_FACEBOOK = "com.facebook.katana"
        const val PKG_FACEBOOK_LITE = "com.facebook.lite"
        private const val IG_PIVOT_DROPDOWN_DELAY_MS = 180L
        private const val IG_PIVOT_RETRY_DELAY_MS = 180L
        private const val FAST_SWIPE_DURATION_MS = 120L
        private const val SAFETY_NET_MIN_DEBOUNCE_MS = 180L
        private const val WATCHDOG_INTERVAL_MS = 250L
        private const val USER_SCROLL_SETTLE_MS = 120L
        private const val MAX_CONSECUTIVE_AUTO_SWIPES = 4
        private const val SWIPE_BREAKER_RESET_MS = 1_800L

        fun platformForPackage(packageName: String): SocialPlatform? = when (packageName) {
            PKG_INSTAGRAM -> SocialPlatform.INSTAGRAM
            PKG_FACEBOOK, PKG_FACEBOOK_LITE -> SocialPlatform.FACEBOOK
            else -> null
        }
    }
}
