package com.wifipulse.analyzer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wifipulse.analyzer.R
import com.wifipulse.analyzer.ui.components.AppTab
import com.wifipulse.analyzer.ui.components.ExpressiveBandSwitcher
import com.wifipulse.analyzer.ui.components.PermissionPromptCard
import com.wifipulse.analyzer.ui.i18n.AppLanguage
import com.wifipulse.analyzer.ui.i18n.ProvideAppLanguage
import com.wifipulse.analyzer.ui.screens.ApListScreen
import com.wifipulse.analyzer.ui.screens.ChannelGraphScreen
import com.wifipulse.analyzer.ui.screens.RecommendationsScreen
import com.wifipulse.analyzer.ui.screens.SignalTrendScreen
import com.wifipulse.analyzer.ui.theme.SignalColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WifiPulseApp(
    viewModel: WifiAnalyzerViewModel,
    onRequestPermissions: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.GRAPH) }

    // Material navigation: Back from a secondary tab returns to the start tab before leaving the app.
    BackHandler(enabled = selectedTab != AppTab.GRAPH) { selectedTab = AppTab.GRAPH }

    val motionScheme = MaterialTheme.motionScheme

    ProvideAppLanguage(language = state.appLanguage) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // Medium/expanded width (tablets, foldables, landscape phones): navigation rail.
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useRail) {
                        // Floating dock: M3E nav items inside a raised, inset pill; content scrolls behind it.
                        Surface(
                            modifier = Modifier
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            shape = RoundedCornerShape(32.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 8.dp,
                            shadowElevation = 10.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            ShortNavigationBar(
                                containerColor = Color.Transparent,
                                windowInsets = WindowInsets(0)
                            ) {
                                AppTab.entries.forEach { tab ->
                                    ShortNavigationBarItem(
                                        selected = tab == selectedTab,
                                        onClick = { selectedTab = tab },
                                        icon = { Icon(tab.icon, contentDescription = null) },
                                        label = { Text(stringResource(tab.labelRes), maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                val layoutDirection = LocalLayoutDirection.current
                // With the floating dock, content runs under it and the lists pad themselves instead.
                val dockPadding = if (useRail) 0.dp else innerPadding.calculateBottomPadding()
                val contentBottomPadding = dockPadding + 16.dp
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = innerPadding.calculateStartPadding(layoutDirection),
                            top = innerPadding.calculateTopPadding(),
                            end = innerPadding.calculateEndPadding(layoutDirection),
                            bottom = innerPadding.calculateBottomPadding() - dockPadding
                        )
                        .consumeWindowInsets(innerPadding)
                ) {
                    if (useRail) {
                        WideNavigationRail(
                            colors = WideNavigationRailDefaults.colors(
                                containerColor = MaterialTheme.colorScheme.background
                            ),
                            windowInsets = WindowInsets(0)
                        ) {
                            AppTab.entries.forEach { tab ->
                                WideNavigationRailItem(
                                    railExpanded = false,
                                    selected = tab == selectedTab,
                                    onClick = { selectedTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = null) },
                                    label = { Text(stringResource(tab.labelRes), maxLines = 1) }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 840.dp)
                                .fillMaxSize()
                        ) {
                            ExpressiveTopHeader(
                                state = state,
                                onRefresh = viewModel::refreshNow,
                                onToggleAutoScan = viewModel::toggleAutoScan,
                                onToggleDemo = viewModel::toggleDemoMode,
                                onSelectLanguage = viewModel::setLanguage
                            )

                            Spacer(Modifier.height(10.dp))

                            ExpressiveBandSwitcher(
                                selectedBand = state.selectedBand,
                                countForBand = state::countForBand,
                                onSelectBand = viewModel::selectBand,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )

                            // Status / Warning Banners (throttling, Wi-Fi disabled, Location disabled)
                            StatusBannerRow(state = state)

                            Spacer(Modifier.height(6.dp))

                            if (!state.hasPermissions && !state.isDemoMode) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp, vertical = 20.dp),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    PermissionPromptCard(
                                        onRequestPermission = onRequestPermissions,
                                        onEnableDemoMode = viewModel::toggleDemoMode
                                    )
                                }
                            } else {
                                AnimatedContent(
                                    targetState = selectedTab,
                                    transitionSpec = { fadeIn(motionScheme.defaultEffectsSpec()) togetherWith fadeOut(motionScheme.defaultEffectsSpec()) },
                                    label = "tabContent",
                                    modifier = Modifier.weight(1f)
                                ) { tab ->
                                    when (tab) {
                                        AppTab.GRAPH -> ChannelGraphScreen(
                                            state = state,
                                            onSelectGraphAp = viewModel::selectGraphAp,
                                            onClearHistory = viewModel::clearAccumulatedAps,
                                            onJumpToRecommendations = { selectedTab = AppTab.RECOMMEND },
                                            contentBottomPadding = contentBottomPadding
                                        )
                                        AppTab.RECOMMEND -> RecommendationsScreen(
                                            state = state,
                                            onToggleExcludeConnected = viewModel::toggleExcludeConnectedAp,
                                            contentBottomPadding = contentBottomPadding
                                        )
                                        AppTab.TREND -> SignalTrendScreen(
                                            state = state,
                                            onToggleTrackedAp = viewModel::toggleTrackedAp,
                                            contentBottomPadding = contentBottomPadding
                                        )
                                        AppTab.LIST -> ApListScreen(
                                            state = state,
                                            onSearchChange = viewModel::updateSearchQuery,
                                            onSortChange = viewModel::updateSortOption,
                                            contentBottomPadding = contentBottomPadding
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveTopHeader(
    state: WifiAnalyzerUiState,
    onRefresh: () -> Unit,
    onToggleAutoScan: () -> Unit,
    onToggleDemo: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    val timeText = when {
        state.isScanning && state.lastUpdatedMs == 0L -> stringResource(R.string.status_scanning)
        state.lastUpdatedMs > 0L -> SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(state.lastUpdatedMs))
        else -> stringResource(R.string.header_not_scanned)
    }

    val isActiveStatus = state.isScanning || state.isAutoScanEnabled
    val pulseAlpha = if (isActiveStatus) {
        val transition = rememberInfiniteTransition(label = "headerPulse")
        val animated by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (state.isScanning) 550 else 1100),
                repeatMode = RepeatMode.Reverse
            ),
            label = "headerPulseAlpha"
        )
        animated
    } else {
        1f
    }

    val statusDotColor = when {
        state.isScanning -> MaterialTheme.colorScheme.primary
        state.isAutoScanEnabled -> SignalColors.excellent
        else -> MaterialTheme.colorScheme.outline
    }

    var languageMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.isDemoMode) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.header_demo_badge),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(pulseAlpha)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Text(
                    text = if (state.isScanning) {
                        stringResource(R.string.header_subtitle_scanning)
                    } else {
                        stringResource(R.string.header_subtitle, timeText)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Box {
                FilledTonalIconButton(
                    onClick = { languageMenuExpanded = true },
                    shapes = IconButtonDefaults.shapes()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = stringResource(R.string.cd_change_language),
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = languageMenuExpanded,
                    onDismissRequest = { languageMenuExpanded = false },
                    shape = RoundedCornerShape(18.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        val isSelected = lang == state.appLanguage
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(lang.labelRes),
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                languageMenuExpanded = false
                                onSelectLanguage(lang)
                            }
                        )
                    }
                }
            }

            FilledTonalIconToggleButton(
                checked = state.isDemoMode,
                onCheckedChange = { onToggleDemo() },
                shapes = IconButtonDefaults.toggleableShapes()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Science,
                    contentDescription = stringResource(R.string.cd_toggle_demo),
                    modifier = Modifier.size(18.dp)
                )
            }

            FilledTonalIconToggleButton(
                checked = state.isAutoScanEnabled,
                onCheckedChange = { onToggleAutoScan() },
                shapes = IconButtonDefaults.toggleableShapes()
            ) {
                Icon(
                    imageVector = if (state.isAutoScanEnabled) {
                        Icons.Rounded.Pause
                    } else {
                        Icons.Rounded.PlayArrow
                    },
                    contentDescription = stringResource(R.string.cd_toggle_autoscan),
                    modifier = Modifier.size(18.dp)
                )
            }

            FilledIconButton(
                onClick = onRefresh,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                if (state.isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_now),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBannerRow(state: WifiAnalyzerUiState) {
    val warningText = when {
        state.isDemoMode -> null
        !state.isWifiEnabled -> stringResource(R.string.warn_wifi_disabled)
        !state.isLocationEnabled -> stringResource(R.string.warn_location_disabled)
        state.isThrottled -> stringResource(R.string.warn_throttled)
        else -> null
    }
    var lastNonNullWarning by remember { mutableStateOf("") }
    if (warningText != null) {
        lastNonNullWarning = warningText
    }

    AnimatedVisibility(
        visible = warningText != null,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = warningText ?: lastNonNullWarning,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}
