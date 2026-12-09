package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FilterSettingsState
import com.example.data.InlineFilterAction
import com.example.data.NavMaskStyle
import com.example.ui.components.PresetOptionCard
import com.example.ui.components.SectionCard
import com.example.ui.components.ServiceStatusHeroCard
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.CobaltSecondary
import com.example.ui.theme.CoralTertiary
import com.example.ui.theme.EmeraldPrimary

@Composable
fun ShieldTabScreen(
    isServiceEnabled: Boolean,
    settings: FilterSettingsState,
    installedApps: InstalledSocialApps,
    activePreset: ProtectionPreset?,
    onToggleMaster: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onResetCounter: () -> Unit,
    onApplyPreset: (ProtectionPreset) -> Unit,
    onJumpToTuning: () -> Unit,
    onJumpToInstagramRules: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("shield_tab_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "hero") {
                ServiceStatusHeroCard(
                    isServiceEnabled = isServiceEnabled,
                    masterEnabled = settings.masterProtectionEnabled,
                    blockedCount = settings.blockedCount,
                    onToggleMaster = onToggleMaster,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onOpenAppInfo = onOpenAppInfo,
                    onResetCounter = onResetCounter,
                )
            }

            item(key = "presets") {
                SectionCard(
                    title = stringResource(R.string.presets_section_title),
                    icon = Icons.Rounded.AutoAwesome,
                    accentColor = EmeraldPrimary,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PresetOptionCard(
                            title = stringResource(R.string.preset_strict_title),
                            description = stringResource(R.string.preset_strict_desc),
                            selected = activePreset == ProtectionPreset.STRICT_ZERO,
                            accentColor = EmeraldPrimary,
                            onClick = { onApplyPreset(ProtectionPreset.STRICT_ZERO) },
                            testTag = "preset_strict_zero_card",
                        )
                        PresetOptionCard(
                            title = stringResource(R.string.preset_friend_safe_title),
                            description = stringResource(R.string.preset_friend_safe_desc),
                            selected = activePreset == ProtectionPreset.FRIEND_SAFE,
                            accentColor = CobaltSecondary,
                            onClick = { onApplyPreset(ProtectionPreset.FRIEND_SAFE) },
                            testTag = "preset_friend_safe_card",
                        )
                        PresetOptionCard(
                            title = stringResource(R.string.preset_light_title),
                            description = stringResource(R.string.preset_light_desc),
                            selected = activePreset == ProtectionPreset.LIGHT_GUARD,
                            accentColor = AmberAccent,
                            onClick = { onApplyPreset(ProtectionPreset.LIGHT_GUARD) },
                            testTag = "preset_light_guard_card",
                        )
                    }
                }
            }

            item(key = "protected_apps") {
                SectionCard(
                    title = stringResource(R.string.status_guarded_apps_title),
                    icon = Icons.Rounded.Apps,
                    accentColor = CobaltSecondary,
                    badgeText = "SCOPED",
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppPresenceChip(
                            name = "Instagram",
                            installed = installedApps.instagramInstalled,
                            accent = CoralTertiary,
                            modifier = Modifier.weight(1f),
                        )
                        AppPresenceChip(
                            name = "Facebook",
                            installed = installedApps.facebookInstalled,
                            accent = CobaltSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        AppPresenceChip(
                            name = "FB Lite",
                            installed = installedApps.facebookLiteInstalled,
                            accent = CobaltSecondary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            item(key = "profile_summary") {
                SectionCard(
                    title = stringResource(R.string.summary_section_title),
                    icon = Icons.Rounded.Tune,
                    accentColor = AmberAccent,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SummaryMetricTile(
                            label = stringResource(R.string.summary_mask_label),
                            value = if (settings.navMaskStyle == NavMaskStyle.REPURPOSE_PILL) {
                                "Friends/Feeds"
                            } else {
                                "Dead Zone"
                            },
                            accent = EmeraldPrimary,
                            onClick = onJumpToTuning,
                            modifier = Modifier.weight(1f),
                        )
                        SummaryMetricTile(
                            label = stringResource(R.string.summary_inline_label),
                            value = when (settings.inlineFilterAction) {
                                InlineFilterAction.AUTO_SCROLL_PAST -> "Auto-Scroll"
                                InlineFilterAction.OVERLAY_SHIELD -> "Shield Veil"
                                InlineFilterAction.BACK_OUT -> "Back Out"
                            },
                            accent = CobaltSecondary,
                            onClick = onJumpToTuning,
                            modifier = Modifier.weight(1f),
                        )
                        SummaryMetricTile(
                            label = stringResource(R.string.summary_dm_grace_label),
                            value = stringResource(
                                if (settings.igAllowReelsFromDms) {
                                    R.string.summary_dm_grace_on
                                } else {
                                    R.string.summary_dm_grace_off
                                },
                            ),
                            accent = AmberAccent,
                            onClick = onJumpToInstagramRules,
                            modifier = Modifier.weight(1f),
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
private fun AppPresenceChip(
    name: String,
    installed: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (installed) accent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (installed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (installed) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = stringResource(
                    if (installed) R.string.status_app_installed else R.string.status_app_not_found,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = if (installed) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SummaryMetricTile(
    label: String,
    value: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
            )
        }
    }
}
