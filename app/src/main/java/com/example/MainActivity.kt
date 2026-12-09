package com.example

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.SocialPlatform
import com.example.ui.AppTab
import com.example.ui.ReelGuardViewModel
import com.example.ui.RulesTabScreen
import com.example.ui.ShieldTabScreen
import com.example.ui.TuningTabScreen
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ReelGuardTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            ReelGuardTheme {
                ReelGuardApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelGuardApp(
    viewModel: ReelGuardViewModel = viewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val rulesPlatform by viewModel.rulesPlatform.collectAsStateWithLifecycle()
    val isServiceEnabled by viewModel.isServiceEnabled.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()

    val activePreset = remember(settings) { viewModel.detectActivePreset(settings) }

    // Auto-refresh live Accessibility Service status & SharedPreferences on ON_RESUME
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onLifecycleResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Return to Shield home tab on system back from secondary tabs
    BackHandler(enabled = selectedTab != AppTab.SHIELD) {
        viewModel.selectTab(AppTab.SHIELD)
    }

    val openAccessibilitySettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    val openAppInfoSettings: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    val topBarTitle = when (selectedTab) {
        AppTab.SHIELD -> stringResource(R.string.app_name)
        AppTab.RULES -> stringResource(R.string.nav_rules)
        AppTab.TUNING -> stringResource(R.string.nav_tuning)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = topBarTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        NavigationBarItem(
                            selected = selectedTab == AppTab.SHIELD,
                            onClick = { viewModel.selectTab(AppTab.SHIELD) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == AppTab.SHIELD) {
                                        Icons.Rounded.Shield
                                    } else {
                                        Icons.Outlined.Shield
                                    },
                                    contentDescription = stringResource(R.string.nav_shield),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_shield)) },
                            modifier = Modifier.testTag("nav_shield_tab"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                selectedTextColor = EmeraldPrimary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                        NavigationBarItem(
                            selected = selectedTab == AppTab.RULES,
                            onClick = { viewModel.selectTab(AppTab.RULES) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == AppTab.RULES) {
                                        Icons.Rounded.Rule
                                    } else {
                                        Icons.Outlined.Rule
                                    },
                                    contentDescription = stringResource(R.string.nav_rules),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_rules)) },
                            modifier = Modifier.testTag("nav_rules_tab"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                selectedTextColor = EmeraldPrimary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                        NavigationBarItem(
                            selected = selectedTab == AppTab.TUNING,
                            onClick = { viewModel.selectTab(AppTab.TUNING) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == AppTab.TUNING) {
                                        Icons.Rounded.Tune
                                    } else {
                                        Icons.Outlined.Tune
                                    },
                                    contentDescription = stringResource(R.string.nav_tuning),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_tuning)) },
                            modifier = Modifier.testTag("nav_tuning_tab"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                selectedTextColor = EmeraldPrimary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        NavigationRailItem(
                            selected = selectedTab == AppTab.SHIELD,
                            onClick = { viewModel.selectTab(AppTab.SHIELD) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == AppTab.SHIELD) {
                                        Icons.Rounded.Shield
                                    } else {
                                        Icons.Outlined.Shield
                                    },
                                    contentDescription = stringResource(R.string.nav_shield),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_shield)) },
                            modifier = Modifier.testTag("nav_rail_shield_tab"),
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                selectedTextColor = EmeraldPrimary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                        NavigationRailItem(
                            selected = selectedTab == AppTab.RULES,
                            onClick = { viewModel.selectTab(AppTab.RULES) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == AppTab.RULES) {
                                        Icons.Rounded.Rule
                                    } else {
                                        Icons.Outlined.Rule
                                    },
                                    contentDescription = stringResource(R.string.nav_rules),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_rules)) },
                            modifier = Modifier.testTag("nav_rail_rules_tab"),
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                selectedTextColor = EmeraldPrimary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                        NavigationRailItem(
                            selected = selectedTab == AppTab.TUNING,
                            onClick = { viewModel.selectTab(AppTab.TUNING) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == AppTab.TUNING) {
                                        Icons.Rounded.Tune
                                    } else {
                                        Icons.Outlined.Tune
                                    },
                                    contentDescription = stringResource(R.string.nav_tuning),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_tuning)) },
                            modifier = Modifier.testTag("nav_rail_tuning_tab"),
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = EmeraldPrimary,
                                selectedTextColor = EmeraldPrimary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }

                when (selectedTab) {
                    AppTab.SHIELD -> ShieldTabScreen(
                        isServiceEnabled = isServiceEnabled,
                        settings = settings,
                        installedApps = installedApps,
                        activePreset = activePreset,
                        onToggleMaster = viewModel::updateMasterProtection,
                        onOpenAccessibilitySettings = openAccessibilitySettings,
                        onOpenAppInfo = openAppInfoSettings,
                        onResetCounter = viewModel::resetBlockedCounter,
                        onApplyPreset = viewModel::applyPreset,
                        onJumpToTuning = { viewModel.selectTab(AppTab.TUNING) },
                        onJumpToInstagramRules = {
                            viewModel.selectRulesPlatform(SocialPlatform.INSTAGRAM)
                            viewModel.selectTab(AppTab.RULES)
                        },
                        modifier = Modifier.weight(1f),
                    )

                    AppTab.RULES -> RulesTabScreen(
                        selectedPlatform = rulesPlatform,
                        settings = settings,
                        viewModel = viewModel,
                        onSelectPlatform = viewModel::selectRulesPlatform,
                        modifier = Modifier.weight(1f),
                    )

                    AppTab.TUNING -> TuningTabScreen(
                        settings = settings,
                        viewModel = viewModel,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
