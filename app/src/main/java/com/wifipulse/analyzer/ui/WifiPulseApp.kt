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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilledIconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wifipulse.analyzer.ui.components.AppTab
import com.wifipulse.analyzer.ui.components.ExpressiveBandSwitcher
import com.wifipulse.analyzer.ui.components.ExpressiveFloatingNavBar
import com.wifipulse.analyzer.ui.components.PermissionPromptCard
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
                    onToggleDemo = viewModel::toggleDemoMode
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

@Composable
private fun ExpressiveTopHeader(
    state: WifiAnalyzerUiState,
    onRefresh: () -> Unit,
    onToggleAutoScan: () -> Unit,
    onToggleDemo: () -> Unit
) {
    val timeText = if (state.lastUpdatedMs > 0L) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(state.lastUpdatedMs))
    } else {
        "尚未掃描"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "WiFi Pulse",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (state.isDemoMode) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "模擬模式",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Text(
                text = "FCC 頻道分析 · 更新 $timeText",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilledTonalIconToggleButton(
                checked = state.isDemoMode,
                onCheckedChange = { onToggleDemo() },
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Science,
                    contentDescription = "切換模擬模式",
                    modifier = Modifier.size(20.dp)
                )
            }

            FilledTonalIconToggleButton(
                checked = state.isAutoScanEnabled,
                onCheckedChange = { onToggleAutoScan() },
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = if (state.isAutoScanEnabled) {
                        Icons.Rounded.Pause
                    } else {
                        Icons.Rounded.PlayArrow
                    },
                    contentDescription = "自動掃描開關",
                    modifier = Modifier.size(20.dp)
                )
            }

            FilledIconButton(
                onClick = onRefresh,
                shape = RoundedCornerShape(18.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "立即掃描",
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
        !state.isWifiEnabled -> "Wi-Fi 目前已關閉，請開啟 Wi-Fi 以進行掃描。"
        !state.isLocationEnabled -> "定位服務未開啟，Android 可能無法回傳周圍 Wi-Fi 掃描結果。"
        state.isThrottled -> "系統觸發 Wi-Fi 掃描頻率限制（每 2 分鐘 4 次），已顯示最新快取資料。可至開發人員選項關閉「Wi-Fi 掃描節流」。"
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
