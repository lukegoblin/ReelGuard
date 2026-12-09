package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FilterSettings
import com.example.data.FilterSettingsState
import com.example.data.InlineFilterAction
import com.example.data.NavMaskStyle
import com.example.ui.components.RadioOptionRow
import com.example.ui.components.SectionCard
import com.example.ui.components.ToggleSettingRow
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.CobaltSecondary
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

@Composable
fun TuningTabScreen(
    settings: FilterSettingsState,
    viewModel: ReelGuardViewModel,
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
                .testTag("tuning_tab_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "nav_mask_style") {
                SectionCard(
                    title = stringResource(R.string.section_nav_mask_style),
                    icon = Icons.Rounded.Layers,
                    accentColor = EmeraldPrimary,
                ) {
                    Spacer(modifier = Modifier.height(6.dp))
                    RadioOptionRow(
                        title = stringResource(R.string.mask_style_repurpose_pill),
                        subtitle = stringResource(R.string.mask_style_repurpose_pill_desc),
                        selected = settings.navMaskStyle == NavMaskStyle.REPURPOSE_PILL,
                        onClick = { viewModel.updateNavMaskStyle(NavMaskStyle.REPURPOSE_PILL) },
                        testTag = "radio_mask_repurpose_pill",
                        accentColor = EmeraldPrimary,
                    )
                    RadioOptionRow(
                        title = stringResource(R.string.mask_style_blank_dead_zone),
                        subtitle = stringResource(R.string.mask_style_blank_dead_zone_desc),
                        selected = settings.navMaskStyle == NavMaskStyle.BLANK_DEAD_ZONE,
                        onClick = { viewModel.updateNavMaskStyle(NavMaskStyle.BLANK_DEAD_ZONE) },
                        testTag = "radio_mask_blank_dead_zone",
                        accentColor = EmeraldPrimary,
                    )
                }
            }

            item(key = "inline_behavior") {
                SectionCard(
                    title = stringResource(R.string.section_inline_behavior),
                    icon = Icons.Rounded.FilterList,
                    accentColor = CobaltSecondary,
                ) {
                    Spacer(modifier = Modifier.height(6.dp))
                    RadioOptionRow(
                        title = stringResource(R.string.inline_action_auto_scroll),
                        subtitle = stringResource(R.string.inline_action_auto_scroll_desc),
                        selected = settings.inlineFilterAction == InlineFilterAction.AUTO_SCROLL_PAST,
                        onClick = {
                            viewModel.updateInlineFilterAction(InlineFilterAction.AUTO_SCROLL_PAST)
                        },
                        testTag = "radio_inline_auto_scroll",
                        accentColor = CobaltSecondary,
                    )
                    RadioOptionRow(
                        title = stringResource(R.string.inline_action_overlay_shield),
                        subtitle = stringResource(R.string.inline_action_overlay_shield_desc),
                        selected = settings.inlineFilterAction == InlineFilterAction.OVERLAY_SHIELD,
                        onClick = {
                            viewModel.updateInlineFilterAction(InlineFilterAction.OVERLAY_SHIELD)
                        },
                        testTag = "radio_inline_overlay_shield",
                        accentColor = CobaltSecondary,
                    )
                    RadioOptionRow(
                        title = stringResource(R.string.inline_action_back_out),
                        subtitle = stringResource(R.string.inline_action_back_out_desc),
                        selected = settings.inlineFilterAction == InlineFilterAction.BACK_OUT,
                        onClick = {
                            viewModel.updateInlineFilterAction(InlineFilterAction.BACK_OUT)
                        },
                        testTag = "radio_inline_back_out",
                        accentColor = CobaltSecondary,
                    )
                }
            }

            item(key = "keywords_cooldown") {
                SectionCard(
                    title = stringResource(R.string.section_keywords_timing),
                    icon = Icons.Rounded.Tune,
                    accentColor = EmeraldPrimary,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = settings.customKeywords,
                            onValueChange = viewModel::updateCustomKeywords,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_keywords_input"),
                            label = { Text(stringResource(R.string.keywords_label)) },
                            supportingText = { Text(stringResource(R.string.keywords_helper)) },
                            minLines = 2,
                            maxLines = 4,
                            shape = MaterialTheme.shapes.small,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedLabelColor = EmeraldPrimary,
                                cursorColor = EmeraldPrimary,
                            ),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = viewModel::restoreDefaultKeywords,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("restore_default_keywords_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.keywords_restore_defaults))
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.cooldown_label),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.cooldown_value_ms,
                                            settings.actionCooldownMs,
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldPrimary,
                                        modifier = Modifier
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                            .testTag("cooldown_value_text"),
                                    )
                                }
                            }

                            Slider(
                                value = settings.actionCooldownMs.toFloat(),
                                onValueChange = { raw ->
                                    val snapped = ((raw / 50f).roundToInt() * 50)
                                        .coerceIn(
                                            FilterSettings.MIN_COOLDOWN_MS,
                                            FilterSettings.MAX_COOLDOWN_MS,
                                        )
                                    viewModel.updateActionCooldownMs(snapped)
                                },
                                valueRange = FilterSettings.MIN_COOLDOWN_MS.toFloat()..
                                    FilterSettings.MAX_COOLDOWN_MS.toFloat(),
                                steps = 24,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("action_cooldown_slider"),
                                colors = SliderDefaults.colors(
                                    thumbColor = EmeraldPrimary,
                                    activeTrackColor = EmeraldPrimary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ),
                            )

                            Text(
                                text = stringResource(R.string.cooldown_range_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item(key = "live_inspector") {
                SectionCard(
                    title = stringResource(R.string.section_inspector),
                    icon = Icons.Rounded.BugReport,
                    accentColor = AmberAccent,
                    badgeText = "1.5s LIVE",
                ) {
                    ToggleSettingRow(
                        title = stringResource(R.string.inspector_toggle_title),
                        subtitle = stringResource(R.string.inspector_toggle_desc),
                        checked = settings.liveInspectorEnabled,
                        onCheckedChange = viewModel::updateLiveInspectorEnabled,
                        testTag = "live_inspector_switch",
                        accentColor = AmberAccent,
                    )

                    val context = LocalContext.current
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = viewModel::refreshSnapshotFromPrefs,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("inspector_refresh_button"),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.inspector_refresh),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    val text = settings.latestInspectorSnapshot
                                    if (text.isNotBlank()) {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                            as? ClipboardManager
                                        clipboard?.setPrimaryClip(
                                            ClipData.newPlainText("ReelGuard Inspector", text),
                                        )
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.inspector_copied),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                                enabled = settings.latestInspectorSnapshot.isNotBlank(),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("inspector_copy_button"),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.inspector_copy),
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            OutlinedButton(
                                onClick = viewModel::clearInspectorSnapshot,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("inspector_clear_button"),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.inspector_clear),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 110.dp, max = 300.dp)
                                .testTag("inspector_snapshot_viewer"),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(14.dp),
                            ) {
                                Text(
                                    text = settings.latestInspectorSnapshot.ifBlank {
                                        stringResource(R.string.inspector_empty_snapshot)
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                    ),
                                    color = if (settings.latestInspectorSnapshot.isBlank()) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        EmeraldPrimary
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "bottom_pad") {
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}
