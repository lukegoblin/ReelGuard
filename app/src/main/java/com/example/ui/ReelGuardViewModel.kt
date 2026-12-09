package com.example.ui

import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import com.example.data.FilterSettings
import com.example.data.FilterSettingsState
import com.example.data.InlineFilterAction
import com.example.data.NavMaskStyle
import com.example.data.SocialPlatform
import com.example.service.AccessibilityStatusHelper
import com.example.service.ReelBlockerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppTab {
    SHIELD,
    RULES,
    TUNING,
}

enum class ProtectionPreset {
    FRIEND_SAFE,
    STRICT_ZERO,
    LIGHT_GUARD,
}

data class InstalledSocialApps(
    val instagramInstalled: Boolean = false,
    val facebookInstalled: Boolean = false,
    val facebookLiteInstalled: Boolean = false,
)

class ReelGuardViewModel(application: Application) : AndroidViewModel(application) {

    private val filterSettings = FilterSettings(application)
    val settings: StateFlow<FilterSettingsState> = filterSettings.state

    private val _selectedTab = MutableStateFlow(AppTab.SHIELD)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _rulesPlatform = MutableStateFlow(SocialPlatform.INSTAGRAM)
    val rulesPlatform: StateFlow<SocialPlatform> = _rulesPlatform.asStateFlow()

    private val _isServiceEnabled = MutableStateFlow(
        AccessibilityStatusHelper.isReelBlockerEnabled(application),
    )
    val isServiceEnabled: StateFlow<Boolean> = _isServiceEnabled.asStateFlow()

    private val _installedApps = MutableStateFlow(detectInstalledApps())
    val installedApps: StateFlow<InstalledSocialApps> = _installedApps.asStateFlow()

    fun onLifecycleResume() {
        filterSettings.refreshFromPrefs()
        _isServiceEnabled.value = AccessibilityStatusHelper.isReelBlockerEnabled(getApplication())
        _installedApps.value = detectInstalledApps()
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun selectRulesPlatform(platform: SocialPlatform) {
        _rulesPlatform.value = platform
    }

    fun applyPreset(preset: ProtectionPreset) {
        when (preset) {
            ProtectionPreset.STRICT_ZERO -> filterSettings.update {
                it.copy(
                    masterProtectionEnabled = true,
                    igMaskReelsTab = true,
                    igAutoPivotFollowing = true,
                    igSafetyNetBlockReelsTab = true,
                    igBlockFullscreenReels = true,
                    igAllowReelsFromDms = true,
                    igBlockNonFriendHomeReels = true,
                    igHideAllHomeReels = true,
                    igBlockExploreTab = true,
                    fbMaskReelsTab = true,
                    fbAutoPivotFeeds = true,
                    fbSafetyNetBlockReelsTab = true,
                    fbBlockFullscreenReels = true,
                    fbRemoveHomeReelsShelves = true,
                    fbFilterNonFriendSuggestedReels = true,
                    fbAllowJoinedCommunityVideos = true,
                    navMaskStyle = NavMaskStyle.BLANK_DEAD_ZONE,
                    inlineFilterAction = InlineFilterAction.AUTO_SCROLL_PAST,
                )
            }

            ProtectionPreset.FRIEND_SAFE -> filterSettings.update {
                it.copy(
                    masterProtectionEnabled = true,
                    igMaskReelsTab = true,
                    igAutoPivotFollowing = true,
                    igSafetyNetBlockReelsTab = true,
                    igBlockFullscreenReels = true,
                    igAllowReelsFromDms = true,
                    igBlockNonFriendHomeReels = true,
                    igHideAllHomeReels = false,
                    igBlockExploreTab = true,
                    fbMaskReelsTab = true,
                    fbAutoPivotFeeds = true,
                    fbSafetyNetBlockReelsTab = true,
                    fbBlockFullscreenReels = true,
                    fbRemoveHomeReelsShelves = true,
                    fbFilterNonFriendSuggestedReels = true,
                    fbAllowJoinedCommunityVideos = true,
                    navMaskStyle = NavMaskStyle.BLANK_DEAD_ZONE,
                    inlineFilterAction = InlineFilterAction.AUTO_SCROLL_PAST,
                )
            }

            ProtectionPreset.LIGHT_GUARD -> filterSettings.update {
                it.copy(
                    masterProtectionEnabled = true,
                    igMaskReelsTab = true,
                    igAutoPivotFollowing = true,
                    igSafetyNetBlockReelsTab = true,
                    igBlockFullscreenReels = false,
                    igAllowReelsFromDms = true,
                    igBlockNonFriendHomeReels = false,
                    igHideAllHomeReels = false,
                    igBlockExploreTab = false,
                    fbMaskReelsTab = true,
                    fbAutoPivotFeeds = true,
                    fbSafetyNetBlockReelsTab = true,
                    fbBlockFullscreenReels = false,
                    fbRemoveHomeReelsShelves = false,
                    fbFilterNonFriendSuggestedReels = false,
                    fbAllowJoinedCommunityVideos = true,
                    navMaskStyle = NavMaskStyle.BLANK_DEAD_ZONE,
                )
            }
        }
    }

    fun detectActivePreset(s: FilterSettingsState): ProtectionPreset? = when {
        s.igHideAllHomeReels && s.igBlockFullscreenReels && s.igMaskReelsTab ->
            ProtectionPreset.STRICT_ZERO

        !s.igBlockFullscreenReels && !s.igBlockNonFriendHomeReels && !s.fbRemoveHomeReelsShelves ->
            ProtectionPreset.LIGHT_GUARD

        s.igMaskReelsTab && s.igBlockNonFriendHomeReels && !s.igHideAllHomeReels ->
            ProtectionPreset.FRIEND_SAFE

        else -> null
    }

    fun resetBlockedCounter() = filterSettings.resetBlockedCount()

    fun updateMasterProtection(enabled: Boolean) =
        filterSettings.update { it.copy(masterProtectionEnabled = enabled) }

    // Instagram toggles
    fun updateIgMaskReelsTab(enabled: Boolean) =
        filterSettings.update { it.copy(igMaskReelsTab = enabled) }

    fun updateIgAutoPivotFollowing(enabled: Boolean) =
        filterSettings.update { it.copy(igAutoPivotFollowing = enabled) }

    fun updateIgSafetyNetBlockReelsTab(enabled: Boolean) =
        filterSettings.update { it.copy(igSafetyNetBlockReelsTab = enabled) }

    fun updateIgBlockFullscreenReels(enabled: Boolean) =
        filterSettings.update { it.copy(igBlockFullscreenReels = enabled) }

    fun updateIgAllowReelsFromDms(enabled: Boolean) =
        filterSettings.update { it.copy(igAllowReelsFromDms = enabled) }

    fun updateIgBlockNonFriendHomeReels(enabled: Boolean) =
        filterSettings.update { it.copy(igBlockNonFriendHomeReels = enabled) }

    fun updateIgHideAllHomeReels(enabled: Boolean) =
        filterSettings.update { it.copy(igHideAllHomeReels = enabled) }

    fun updateIgBlockExploreTab(enabled: Boolean) =
        filterSettings.update { it.copy(igBlockExploreTab = enabled) }

    // Facebook toggles
    fun updateFbMaskReelsTab(enabled: Boolean) =
        filterSettings.update { it.copy(fbMaskReelsTab = enabled) }

    fun updateFbAutoPivotFeeds(enabled: Boolean) =
        filterSettings.update { it.copy(fbAutoPivotFeeds = enabled) }

    fun updateFbSafetyNetBlockReelsTab(enabled: Boolean) =
        filterSettings.update { it.copy(fbSafetyNetBlockReelsTab = enabled) }

    fun updateFbBlockFullscreenReels(enabled: Boolean) =
        filterSettings.update { it.copy(fbBlockFullscreenReels = enabled) }

    fun updateFbRemoveHomeReelsShelves(enabled: Boolean) =
        filterSettings.update { it.copy(fbRemoveHomeReelsShelves = enabled) }

    fun updateFbFilterNonFriendSuggestedReels(enabled: Boolean) =
        filterSettings.update { it.copy(fbFilterNonFriendSuggestedReels = enabled) }

    fun updateFbAllowJoinedCommunityVideos(enabled: Boolean) =
        filterSettings.update { it.copy(fbAllowJoinedCommunityVideos = enabled) }

    // Tuning & Inspector
    fun updateNavMaskStyle(style: NavMaskStyle) =
        filterSettings.update { it.copy(navMaskStyle = style) }

    fun updateInlineFilterAction(action: InlineFilterAction) =
        filterSettings.update { it.copy(inlineFilterAction = action) }

    fun updateCustomKeywords(keywords: String) =
        filterSettings.update { it.copy(customKeywords = keywords) }

    fun restoreDefaultKeywords() =
        filterSettings.update { it.copy(customKeywords = FilterSettings.DEFAULT_KEYWORDS) }

    fun updateActionCooldownMs(ms: Int) =
        filterSettings.update { it.copy(actionCooldownMs = ms) }

    fun updateLiveInspectorEnabled(enabled: Boolean) =
        filterSettings.update { it.copy(liveInspectorEnabled = enabled) }

    fun refreshSnapshotFromPrefs() = filterSettings.refreshFromPrefs()

    fun clearInspectorSnapshot() = filterSettings.saveInspectorSnapshot("")

    private fun detectInstalledApps(): InstalledSocialApps {
        val pm = getApplication<Application>().packageManager
        return InstalledSocialApps(
            instagramInstalled = isPackageInstalled(pm, ReelBlockerService.PKG_INSTAGRAM),
            facebookInstalled = isPackageInstalled(pm, ReelBlockerService.PKG_FACEBOOK),
            facebookLiteInstalled = isPackageInstalled(pm, ReelBlockerService.PKG_FACEBOOK_LITE),
        )
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean =
        try {
            pm.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
}
