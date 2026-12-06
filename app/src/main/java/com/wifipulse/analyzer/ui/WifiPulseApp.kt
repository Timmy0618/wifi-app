package com.wifipulse.analyzer.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wifipulse.analyzer.R
import com.wifipulse.analyzer.ui.components.AppTab
import com.wifipulse.analyzer.ui.components.ExpressiveBandSwitcher
import com.wifipulse.analyzer.ui.components.ExpressiveFloatingNavBar
import com.wifipulse.analyzer.ui.components.PermissionPromptCard
import com.wifipulse.analyzer.ui.i18n.AppLanguage
import com.wifipulse.analyzer.ui.i18n.ProvideAppLanguage
import com.wifipulse.analyzer.ui.screens.ApListScreen
import com.wifipulse.analyzer.ui.screens.ChannelGraphScreen
import com.wifipulse.analyzer.ui.screens.RecommendationsScreen
import com.wifipulse.analyzer.ui.screens.SignalTrendScreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WifiPulseApp(
    viewModel: WifiAnalyzerViewModel,
    onRequestPermissions: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.GRAPH) }

    ProvideAppLanguage(language = state.appLanguage) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background
        ) { _ ->
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    // M3E Top Expressive Header
                    ExpressiveTopHeader(
                        state = state,
                        onRefresh = viewModel::refreshNow,
                        onToggleAutoScan = viewModel::toggleAutoScan,
                        onToggleDemo = viewModel::toggleDemoMode,
                        onSelectLanguage = viewModel::setLanguage
                    )

                    Spacer(Modifier.height(10.dp))

                    // M3E Connected Band Switcher (2.4 GHz / 5 GHz / 6 GHz)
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
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "tabContent",
                            modifier = Modifier.weight(1f)
                        ) { tab ->
                            when (tab) {
                                AppTab.GRAPH -> ChannelGraphScreen(
                                    state = state,
                                    onSelectGraphAp = viewModel::selectGraphAp,
                                    onJumpToRecommendations = { selectedTab = AppTab.RECOMMEND }
                                )
                                AppTab.RECOMMEND -> RecommendationsScreen(
                                    state = state,
                                    onToggleExcludeConnected = viewModel::toggleExcludeConnectedAp
                                )
                                AppTab.TREND -> SignalTrendScreen(
                                    state = state,
                                    onToggleTrackedAp = viewModel::toggleTrackedAp
                                )
                                AppTab.LIST -> ApListScreen(
                                    state = state,
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onSortChange = viewModel::updateSortOption
                                )
                            }
                        }
                    }
                }

                // M3E Floating Pill Bottom Navigation Dock
                ExpressiveFloatingNavBar(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                )
            }
        }
    }
}

@Composable
private fun ExpressiveTopHeader(
    state: WifiAnalyzerUiState,
    onRefresh: () -> Unit,
    onToggleAutoScan: () -> Unit,
    onToggleDemo: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    val timeText = if (state.lastUpdatedMs > 0L) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(state.lastUpdatedMs))
    } else {
        stringResource(R.string.header_not_scanned)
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
            Text(
                text = stringResource(R.string.header_subtitle, timeText),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box {
                FilledTonalIconButton(
                    onClick = { languageMenuExpanded = true },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(38.dp)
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
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.size(38.dp)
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
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.size(38.dp)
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
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.size(40.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.cd_refresh_now),
                    modifier = Modifier.size(20.dp)
                )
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
    } ?: return

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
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
                text = warningText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}
