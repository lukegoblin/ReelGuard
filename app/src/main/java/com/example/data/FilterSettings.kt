package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SocialPlatform {
    INSTAGRAM,
    FACEBOOK,
}

enum class NavMaskStyle {
    REPURPOSE_PILL,
    BLANK_DEAD_ZONE,
}

enum class InlineFilterAction {
    AUTO_SCROLL_PAST,
    OVERLAY_SHIELD,
    BACK_OUT,
}

data class FilterSettingsState(
    val masterProtectionEnabled: Boolean = true,
    // Instagram controls
    val igMaskReelsTab: Boolean = true,
    val igAutoPivotFollowing: Boolean = true,
    val igSafetyNetBlockReelsTab: Boolean = true,
    val igBlockFullscreenReels: Boolean = true,
    val igAllowReelsFromDms: Boolean = true,
    val igBlockNonFriendHomeReels: Boolean = true,
    val igHideAllHomeReels: Boolean = true,
    val igBlockExploreTab: Boolean = true,
    // Facebook controls
    val fbMaskReelsTab: Boolean = true,
    val fbAutoPivotFeeds: Boolean = true,
    val fbSafetyNetBlockReelsTab: Boolean = true,
    val fbBlockFullscreenReels: Boolean = true,
    val fbRemoveHomeReelsShelves: Boolean = true,
    val fbFilterNonFriendSuggestedReels: Boolean = true,
    val fbAllowJoinedCommunityVideos: Boolean = true,
    // Behavior selectors (stealth blank dead zone + fast auto-scroll past by default)
    val navMaskStyle: NavMaskStyle = NavMaskStyle.BLANK_DEAD_ZONE,
    val inlineFilterAction: InlineFilterAction = InlineFilterAction.AUTO_SCROLL_PAST,
    // Keywords & timing
    val customKeywords: String = FilterSettings.DEFAULT_KEYWORDS,
    val actionCooldownMs: Int = FilterSettings.DEFAULT_COOLDOWN_MS,
    // Metrics & live inspector
    val blockedCount: Int = 0,
    val liveInspectorEnabled: Boolean = false,
    val latestInspectorSnapshot: String = "",
) {
    fun parsedKeywords(): List<String> =
        customKeywords
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}

class FilterSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state: MutableStateFlow<FilterSettingsState>
    val state: StateFlow<FilterSettingsState>

    init {
        migrateIfNeeded()
        _state = MutableStateFlow(readFromPrefs())
        state = _state.asStateFlow()
    }

    /**
     * One-time upgrade from schema v1 so existing installs automatically adopt
     * the blank Reels-tab dead zone, Hide ALL Homepage Reels, and fast Auto-Scroll defaults.
     */
    private fun migrateIfNeeded() {
        val version = prefs.getInt(KEY_PREFS_VERSION, 1)
        if (version < CURRENT_PREFS_VERSION) {
            prefs.edit()
                .putInt(KEY_PREFS_VERSION, CURRENT_PREFS_VERSION)
                .putString(KEY_NAV_MASK_STYLE, NavMaskStyle.BLANK_DEAD_ZONE.name)
                .putString(KEY_INLINE_FILTER_ACTION, InlineFilterAction.AUTO_SCROLL_PAST.name)
                .putBoolean(KEY_IG_HIDE_ALL_HOME_REELS, true)
                .putInt(KEY_ACTION_COOLDOWN_MS, DEFAULT_COOLDOWN_MS)
                .apply()
        }
    }

    fun refreshFromPrefs() {
        _state.value = readFromPrefs()
    }

    fun update(transform: (FilterSettingsState) -> FilterSettingsState) {
        val next = transform(_state.value).let { candidate ->
            candidate.copy(
                actionCooldownMs = candidate.actionCooldownMs.coerceIn(MIN_COOLDOWN_MS, MAX_COOLDOWN_MS),
            )
        }
        writeToPrefs(next)
        _state.value = next
    }

    fun incrementBlockedCount(delta: Int = 1) {
        if (delta <= 0) return
        val updated = _state.value.blockedCount + delta
        prefs.edit().putInt(KEY_BLOCKED_COUNT, updated).apply()
        _state.value = _state.value.copy(blockedCount = updated)
    }

    fun resetBlockedCount() {
        prefs.edit().putInt(KEY_BLOCKED_COUNT, 0).apply()
        _state.value = _state.value.copy(blockedCount = 0)
    }

    fun saveInspectorSnapshot(snapshot: String) {
        val trimmed = snapshot.take(MAX_SNAPSHOT_CHARS)
        prefs.edit().putString(KEY_INSPECTOR_SNAPSHOT, trimmed).apply()
        _state.value = _state.value.copy(latestInspectorSnapshot = trimmed)
    }

    private fun readFromPrefs(): FilterSettingsState {
        val maskStyleName = prefs.getString(KEY_NAV_MASK_STYLE, NavMaskStyle.BLANK_DEAD_ZONE.name)
        val inlineActionName =
            prefs.getString(KEY_INLINE_FILTER_ACTION, InlineFilterAction.AUTO_SCROLL_PAST.name)

        return FilterSettingsState(
            masterProtectionEnabled = prefs.getBoolean(KEY_MASTER_ENABLED, true),
            igMaskReelsTab = prefs.getBoolean(KEY_IG_MASK_REELS_TAB, true),
            igAutoPivotFollowing = prefs.getBoolean(KEY_IG_AUTO_PIVOT_FOLLOWING, true),
            igSafetyNetBlockReelsTab = prefs.getBoolean(KEY_IG_SAFETY_NET_REELS_TAB, true),
            igBlockFullscreenReels = prefs.getBoolean(KEY_IG_BLOCK_FULLSCREEN_REELS, true),
            igAllowReelsFromDms = prefs.getBoolean(KEY_IG_ALLOW_REELS_FROM_DMS, true),
            igBlockNonFriendHomeReels = prefs.getBoolean(KEY_IG_BLOCK_NON_FRIEND_HOME_REELS, true),
            igHideAllHomeReels = prefs.getBoolean(KEY_IG_HIDE_ALL_HOME_REELS, true),
            igBlockExploreTab = prefs.getBoolean(KEY_IG_BLOCK_EXPLORE_TAB, true),
            fbMaskReelsTab = prefs.getBoolean(KEY_FB_MASK_REELS_TAB, true),
            fbAutoPivotFeeds = prefs.getBoolean(KEY_FB_AUTO_PIVOT_FEEDS, true),
            fbSafetyNetBlockReelsTab = prefs.getBoolean(KEY_FB_SAFETY_NET_REELS_TAB, true),
            fbBlockFullscreenReels = prefs.getBoolean(KEY_FB_BLOCK_FULLSCREEN_REELS, true),
            fbRemoveHomeReelsShelves = prefs.getBoolean(KEY_FB_REMOVE_HOME_REELS_SHELVES, true),
            fbFilterNonFriendSuggestedReels =
                prefs.getBoolean(KEY_FB_FILTER_NON_FRIEND_SUGGESTED, true),
            fbAllowJoinedCommunityVideos =
                prefs.getBoolean(KEY_FB_ALLOW_JOINED_COMMUNITIES, true),
            navMaskStyle = runCatching { NavMaskStyle.valueOf(maskStyleName.orEmpty()) }
                .getOrDefault(NavMaskStyle.BLANK_DEAD_ZONE),
            inlineFilterAction = runCatching { InlineFilterAction.valueOf(inlineActionName.orEmpty()) }
                .getOrDefault(InlineFilterAction.AUTO_SCROLL_PAST),
            customKeywords = prefs.getString(KEY_CUSTOM_KEYWORDS, DEFAULT_KEYWORDS)
                ?: DEFAULT_KEYWORDS,
            actionCooldownMs = prefs.getInt(KEY_ACTION_COOLDOWN_MS, DEFAULT_COOLDOWN_MS)
                .coerceIn(MIN_COOLDOWN_MS, MAX_COOLDOWN_MS),
            blockedCount = prefs.getInt(KEY_BLOCKED_COUNT, 0),
            liveInspectorEnabled = prefs.getBoolean(KEY_LIVE_INSPECTOR_ENABLED, false),
            latestInspectorSnapshot = prefs.getString(KEY_INSPECTOR_SNAPSHOT, "").orEmpty(),
        )
    }

    private fun writeToPrefs(s: FilterSettingsState) {
        prefs.edit()
            .putInt(KEY_PREFS_VERSION, CURRENT_PREFS_VERSION)
            .putBoolean(KEY_MASTER_ENABLED, s.masterProtectionEnabled)
            .putBoolean(KEY_IG_MASK_REELS_TAB, s.igMaskReelsTab)
            .putBoolean(KEY_IG_AUTO_PIVOT_FOLLOWING, s.igAutoPivotFollowing)
            .putBoolean(KEY_IG_SAFETY_NET_REELS_TAB, s.igSafetyNetBlockReelsTab)
            .putBoolean(KEY_IG_BLOCK_FULLSCREEN_REELS, s.igBlockFullscreenReels)
            .putBoolean(KEY_IG_ALLOW_REELS_FROM_DMS, s.igAllowReelsFromDms)
            .putBoolean(KEY_IG_BLOCK_NON_FRIEND_HOME_REELS, s.igBlockNonFriendHomeReels)
            .putBoolean(KEY_IG_HIDE_ALL_HOME_REELS, s.igHideAllHomeReels)
            .putBoolean(KEY_IG_BLOCK_EXPLORE_TAB, s.igBlockExploreTab)
            .putBoolean(KEY_FB_MASK_REELS_TAB, s.fbMaskReelsTab)
            .putBoolean(KEY_FB_AUTO_PIVOT_FEEDS, s.fbAutoPivotFeeds)
            .putBoolean(KEY_FB_SAFETY_NET_REELS_TAB, s.fbSafetyNetBlockReelsTab)
            .putBoolean(KEY_FB_BLOCK_FULLSCREEN_REELS, s.fbBlockFullscreenReels)
            .putBoolean(KEY_FB_REMOVE_HOME_REELS_SHELVES, s.fbRemoveHomeReelsShelves)
            .putBoolean(KEY_FB_FILTER_NON_FRIEND_SUGGESTED, s.fbFilterNonFriendSuggestedReels)
            .putBoolean(KEY_FB_ALLOW_JOINED_COMMUNITIES, s.fbAllowJoinedCommunityVideos)
            .putString(KEY_NAV_MASK_STYLE, s.navMaskStyle.name)
            .putString(KEY_INLINE_FILTER_ACTION, s.inlineFilterAction.name)
            .putString(KEY_CUSTOM_KEYWORDS, s.customKeywords)
            .putInt(KEY_ACTION_COOLDOWN_MS, s.actionCooldownMs)
            .putInt(KEY_BLOCKED_COUNT, s.blockedCount)
            .putBoolean(KEY_LIVE_INSPECTOR_ENABLED, s.liveInspectorEnabled)
            .putString(KEY_INSPECTOR_SNAPSHOT, s.latestInspectorSnapshot)
            .apply()
    }

    companion object {
        const val PREFS_NAME = "reelguard_filter_settings"
        const val DEFAULT_KEYWORDS =
            "Suggested for you,Suggested reels,Reels and short videos,Watch more reels,Sponsored"
        const val MIN_COOLDOWN_MS = 250
        const val MAX_COOLDOWN_MS = 1500
        const val DEFAULT_COOLDOWN_MS = 350
        const val DM_GRACE_WINDOW_MS = 12_000L
        const val INSPECTOR_THROTTLE_MS = 1_500L
        private const val CURRENT_PREFS_VERSION = 2
        private const val MAX_SNAPSHOT_CHARS = 8_000

        private const val KEY_PREFS_VERSION = "prefs_schema_version"
        private const val KEY_MASTER_ENABLED = "master_enabled"
        private const val KEY_IG_MASK_REELS_TAB = "ig_mask_reels_tab"
        private const val KEY_IG_AUTO_PIVOT_FOLLOWING = "ig_auto_pivot_following"
        private const val KEY_IG_SAFETY_NET_REELS_TAB = "ig_safety_net_reels_tab"
        private const val KEY_IG_BLOCK_FULLSCREEN_REELS = "ig_block_fullscreen_reels"
        private const val KEY_IG_ALLOW_REELS_FROM_DMS = "ig_allow_reels_from_dms"
        private const val KEY_IG_BLOCK_NON_FRIEND_HOME_REELS = "ig_block_non_friend_home_reels"
        private const val KEY_IG_HIDE_ALL_HOME_REELS = "ig_hide_all_home_reels"
        private const val KEY_IG_BLOCK_EXPLORE_TAB = "ig_block_explore_tab"
        private const val KEY_FB_MASK_REELS_TAB = "fb_mask_reels_tab"
        private const val KEY_FB_AUTO_PIVOT_FEEDS = "fb_auto_pivot_feeds"
        private const val KEY_FB_SAFETY_NET_REELS_TAB = "fb_safety_net_reels_tab"
        private const val KEY_FB_BLOCK_FULLSCREEN_REELS = "fb_block_fullscreen_reels"
        private const val KEY_FB_REMOVE_HOME_REELS_SHELVES = "fb_remove_home_shelves"
        private const val KEY_FB_FILTER_NON_FRIEND_SUGGESTED = "fb_filter_non_friend_suggested"
        private const val KEY_FB_ALLOW_JOINED_COMMUNITIES = "fb_allow_joined_communities"
        private const val KEY_NAV_MASK_STYLE = "nav_mask_style"
        private const val KEY_INLINE_FILTER_ACTION = "inline_filter_action"
        private const val KEY_CUSTOM_KEYWORDS = "custom_keywords"
        private const val KEY_ACTION_COOLDOWN_MS = "action_cooldown_ms"
        private const val KEY_BLOCKED_COUNT = "blocked_count"
        private const val KEY_LIVE_INSPECTOR_ENABLED = "live_inspector_enabled"
        private const val KEY_INSPECTOR_SNAPSHOT = "inspector_snapshot"
    }
}
