package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayDisabled
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FilterSettingsState
import com.example.data.SocialPlatform
import com.example.ui.components.SectionCard
import com.example.ui.components.ToggleSettingRow
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.CobaltSecondary
import com.example.ui.theme.CoralTertiary
import com.example.ui.theme.EmeraldPrimary

@Composable
fun RulesTabScreen(
    selectedPlatform: SocialPlatform,
    settings: FilterSettingsState,
    viewModel: ReelGuardViewModel,
    onSelectPlatform: (SocialPlatform) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = settings.masterProtectionEnabled

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("rules_tab_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "platform_switcher") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PlatformSegmentButton(
                            label = stringResource(R.string.rules_platform_instagram),
                            icon = Icons.Rounded.CameraAlt,
                            selected = selectedPlatform == SocialPlatform.INSTAGRAM,
                            accent = CoralTertiary,
                            onClick = { onSelectPlatform(SocialPlatform.INSTAGRAM) },
                            testTag = "rules_segment_instagram",
                            modifier = Modifier.weight(1f),
                        )
                        PlatformSegmentButton(
                            label = stringResource(R.string.rules_platform_facebook),
                            icon = Icons.Rounded.Groups,
                            selected = selectedPlatform == SocialPlatform.FACEBOOK,
                            accent = CobaltSecondary,
                            onClick = { onSelectPlatform(SocialPlatform.FACEBOOK) },
                            testTag = "rules_segment_facebook",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (selectedPlatform == SocialPlatform.INSTAGRAM) {
                item(key = "ig_nav") {
                    SectionCard(
                        title = stringResource(R.string.rules_group_navigation),
                        icon = Icons.Rounded.Explore,
                        accentColor = CoralTertiary,
                    ) {
                        ToggleSettingRow(
                            title = stringResource(R.string.ig_mask_reels_tab),
                            subtitle = stringResource(R.string.ig_mask_reels_tab_desc),
                            checked = settings.igMaskReelsTab,
                            onCheckedChange = viewModel::updateIgMaskReelsTab,
                            testTag = "ig_mask_reels_tab_switch",
                            enabled = enabled,
                            accentColor = CoralTertiary,
                        )
                        ToggleSettingRow(
                            title = stringResource(R.string.ig_auto_pivot_following),
                            subtitle = stringResource(R.string.ig_auto_pivot_following_desc),
                            checked = settings.igAutoPivotFollowing,
                            onCheckedChange = viewModel::updateIgAutoPivotFollowing,
                            testTag = "ig_auto_pivot_following_switch",
                            enabled = enabled,
                            accentColor = CoralTertiary,
                        )
                        ToggleSettingRow(
                            title = stringResource(R.string.ig_block_explore_tab),
                            subtitle = stringResource(R.string.ig_block_explore_tab_desc),
                            checked = settings.igBlockExploreTab,
                            onCheckedChange = viewModel::updateIgBlockExploreTab,
                            testTag = "ig_block_explore_tab_switch",
                            enabled = enabled,
                            accentColor = CoralTertiary,
                            showDivider = false,
                        )
                    }
                }

                item(key = "ig_player") {
                    SectionCard(
                        title = stringResource(R.string.rules_group_player),
                        icon = Icons.Rounded.PlayDisabled,
                        accentColor = CoralTertiary,
                    ) {
                        ToggleSettingRow(
                            title = stringResource(R.string.ig_safety_net_reels_tab),
                            subtitle = stringResource(R.string.ig_safety_net_reels_tab_desc),
                            checked = settings.igSafetyNetBlockReelsTab,
                            onCheckedChange = viewModel::updateIgSafetyNetBlockReelsTab,
                            testTag = "ig_safety_net_reels_tab_switch",
                            enabled = enabled,
                            accentColor = CoralTertiary,
                        )
                        ToggleSettingRow(
                            title = stringResource(R.string.ig_block_fullscreen_reels),
                            subtitle = stringResource(R.string.ig_block_fullscreen_reels_desc),
                            checked = settings.igBlockFullscreenReels,
                            onCheckedChange = viewModel::updateIgBlockFullscreenReels,
                            testTag = "ig_block_fullscreen_reels_switch",
                            enabled = enabled,
                            accentColor = CoralTertiary,
                        )
                        ToggleSettingRow(
                            title = stringResource(R.string.ig_allow_reels_from_dms),
                            subtitle = stringResource(R.string.ig_allow_reels_from_dms_desc),
                            checked = settings.igAllowReelsFromDms,
                            onCheckedChange = viewModel::updateIgAllowReelsFromDms,
                            testTag = "ig_allow_reels_from_dms_switch",
                            enabled = enabled,
                            accentColor = AmberAccent,
                            showDivider = false,
                        )
                    }
                }

                item(key = "ig_feed") {
                    SectionCard(
                        title = stringResource(R.string.rules_group_feed),
                        icon = Icons.Rounded.ViewStream,
                        accentColor = CoralTertiary,
                    ) {
                        ToggleSettingRow(
                            title = stringResource(R.string.ig_block_non_friend_home_reels),
                            subtitle = stringResource(R.string.ig_block_non_friend_home_reels_desc),
                            checked = settings.igBlockNonFriendHomeReels,
                            onCheckedChange = viewModel::updateIgBlockNonFriendHomeReels,
                            testTag = "ig_block_non_friend_home_reels_switch",
                            enabled = enabled,
                            accentColor = CoralTertiary,
                        )
                        ToggleSettingRow(
                            title = stringResource(R.string.ig_hide_all_home_reels),
                            subtitle = stringResource(R.string.ig_hide_all_home_reels_desc),
                            checked = settings.igHideAllHomeReels,
                            onCheckedChange = viewModel::updateIgHideAllHomeReels,
                            testTag = "ig_hide_all_home_reels_switch",
                            enabled = enabled,
                            accentColor = CoralTertiary,
                            showDivider = false,
                        )
                    }
                }
            } else {
                item(key = "fb_nav") {
                    SectionCard(
                        title = stringResource(R.string.rules_group_navigation),
                        icon = Icons.Rounded.Explore,
                        accentColor = CobaltSecondary,
                    ) {
                        ToggleSettingRow(
                            title = stringResource(R.string.fb_mask_reels_tab),
                            subtitle = stringResource(R.string.fb_mask_reels_tab_desc),
                            checked = settings.fbMaskReelsTab,
                            onCheckedChange = viewModel::updateFbMaskReelsTab,
                            testTag = "fb_mask_reels_tab_switch",
                            enabled = enabled,
                            accentColor = CobaltSecondary,
                        )
                        ToggleSettingRow(
                            title = stringResource(R.string.fb_auto_pivot_feeds),
                            subtitle = stringResource(R.string.fb_auto_pivot_feeds_desc),
                            checked = settings.fbAutoPivotFeeds,
                            onCheckedChange = viewModel::updateFbAutoPivotFeeds,
                            testTag = "fb_auto_pivot_feeds_switch",
                            enabled = enabled,
                            accentColor = CobaltSecondary,
                            showDivider = false,
                        )
                    }
                }

                item(key = "fb_player") {
                    SectionCard(
                        title = stringResource(R.string.rules_group_player),
                        icon = Icons.Rounded.PlayDisabled,
                        accentColor = CobaltSecondary,
                    ) {
                        ToggleSettingRow(
                            title = stringResource(R.string.fb_safety_net_reels_tab),
                            subtitle = stringResource(R.string.fb_safety_net_reels_tab_desc),
                            checked = settings.fbSafetyNetBlockReelsTab,
                            onCheckedChange = viewModel::updateFbSafetyNetBlockReelsTab,
                            testTag = "fb_safety_net_reels_tab_switch",
                            enabled = enabled,
                            accentColor = CobaltSecondary,
                        )
                        ToggleSettingRow(
                            title = stringResource(R.string.fb_block_fullscreen_reels),
                            subtitle = stringResource(R.string.fb_block_fullscreen_reels_desc),
                            checked = settings.fbBlockFullscreenReels,
                            onCheckedChange = viewModel::updateFbBlockFullscreenReels,
                            testTag = "fb_block_fullscreen_reels_switch",
                            enabled = enabled,
                            accentColor = CobaltSecondary,
                            showDivider = false,
                        )
                    }
                }

                item(key = "fb_feed") {
                    SectionCard(
                        title = stringResource(R.string.rules_group_feed),
                        icon = Icons.Rounded.ViewStream,
                        accentColor = CobaltSecondary,
                    ) {
                        ToggleSettingRow(
                            title = stringResource(R.string.fb_remove_home_shelves),
                            subtitle = stringResource(R.string.fb_remove_home_shelves_desc),
                            checked = settings.fbRemoveHomeReelsShelves,
                            onCheckedChange = viewModel::updateFbRemoveHomeReelsShelves,
                            testTag = "fb_remove_home_shelves_switch",
                            enabled = enabled,
                            accentColor = CobaltSecondary,
                        )
                        ToggleSettingRow(
                            title = stringResource(R.string.fb_filter_non_friend_reels),
                            subtitle = stringResource(R.string.fb_filter_non_friend_reels_desc),
                            checked = settings.fbFilterNonFriendSuggestedReels,
                            onCheckedChange = viewModel::updateFbFilterNonFriendSuggestedReels,
                            testTag = "fb_filter_non_friend_reels_switch",
                            enabled = enabled,
                            accentColor = CobaltSecondary,
                        )
                        ToggleSettingRow(
                            title = stringResource(R.string.fb_allow_joined_communities),
                            subtitle = stringResource(R.string.fb_allow_joined_communities_desc),
                            checked = settings.fbAllowJoinedCommunityVideos,
                            onCheckedChange = viewModel::updateFbAllowJoinedCommunityVideos,
                            testTag = "fb_allow_joined_communities_switch",
                            enabled = enabled,
                            accentColor = EmeraldPrimary,
                            showDivider = false,
                        )
                    }
                }
            }

            item(key = "bottom_pad") {
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun PlatformSegmentButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(13.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
