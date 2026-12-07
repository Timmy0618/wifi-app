package com.wifipulse.analyzer.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wifipulse.analyzer.R
import com.wifipulse.analyzer.domain.session.WifiSessionState
import com.wifipulse.analyzer.model.CurrentConnectionInfo
import com.wifipulse.analyzer.model.SignalStabilityMetrics
import com.wifipulse.analyzer.model.StabilityLevel
import com.wifipulse.analyzer.ui.components.SignalTrendCanvas
import com.wifipulse.analyzer.ui.i18n.localizedDescription
import com.wifipulse.analyzer.ui.i18n.localizedLabel
import com.wifipulse.analyzer.ui.i18n.localizedShortLabel
import com.wifipulse.analyzer.ui.i18n.localizedSsid
import com.wifipulse.analyzer.ui.theme.SignalColors
import java.util.Locale

@Composable
fun SignalTrendScreen(
    state: WifiSessionState,
    onToggleTrackedAp: (String) -> Unit,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 16.dp
) {
    val bandAps = state.bandAccessPoints
    val trackedBandAps = state.trackedBandAccessPoints
    val stability = state.connectedStability

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentBottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Real-time 1 Hz Signal Stability Hero Card for the currently connected Wi-Fi
        if (state.currentConnection != null && stability != null) {
            item {
                SignalStabilityCard(
                    connection = state.currentConnection,
                    metrics = stability,
                    isLive = state.isAutoScanEnabled
                )
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.trend_card_title, state.selectedBand.displayName),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.trend_card_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))

                    SignalTrendCanvas(
                        trackedAccessPoints = trackedBandAps,
                        signalHistory = state.signalHistory,
                        referenceTimestampMs = state.lastUpdatedMs
                    )
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.trend_tracked_header, trackedBandAps.size, bandAps.size),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
            )
        }

        if (bandAps.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = stringResource(R.string.trend_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(bandAps, key = { it.normalizedBssid }) { ap ->
                val isTracked = ap.normalizedBssid in state.trackedBssids
                val lineColor = SignalColors.forBssid(ap.normalizedBssid)
                val rssiColor = SignalColors.forRssi(ap.rssiDbm)

                Surface(
                    checked = isTracked,
                    onCheckedChange = { onToggleTrackedAp(ap.bssid) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = if (isTracked) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = if (isTracked) {
                        BorderStroke(1.5.dp, lineColor.copy(alpha = 0.65f))
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isTracked) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = null,
                                    tint = if (isTracked) lineColor else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(22.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(lineColor)
                                )
                                Column {
                                    Text(
                                        text = ap.localizedSsid(),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Ch ${ap.primaryChannel} (${ap.channelWidth.label}) · ${ap.standard.localizedShortLabel()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(Modifier.width(8.dp))

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${ap.rssiDbm} dBm",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = rssiColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "${ap.signalQualityPercent}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { ap.signalQualityPercent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = lineColor,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalStabilityCard(
    connection: CurrentConnectionInfo,
    metrics: SignalStabilityMetrics,
    isLive: Boolean
) {
    val badgeColor = when (metrics.level) {
        StabilityLevel.VERY_STABLE -> SignalColors.excellent
        StabilityLevel.STABLE -> SignalColors.good
        StabilityLevel.FLUCTUATING -> SignalColors.moderate
        StabilityLevel.UNSTABLE -> SignalColors.weak
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.5.dp, badgeColor.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(badgeColor.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MonitorHeart,
                            contentDescription = null,
                            tint = badgeColor
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isLive) SignalColors.excellent else MaterialTheme.colorScheme.outline)
                            )
                            Text(
                                text = if (isLive) {
                                    stringResource(R.string.stability_live_label, connection.localizedSsid())
                                } else {
                                    stringResource(R.string.stability_paused_label, connection.localizedSsid())
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 1
                            )
                        }
                        Text(
                            text = stringResource(R.string.stability_title, metrics.level.localizedLabel()),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = badgeColor.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = "${connection.rssiDbm} dBm",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = badgeColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Text(
                text = metrics.level.localizedDescription(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StabilityStatPill(
                    label = stringResource(R.string.stability_avg),
                    value = String.format(Locale.US, "%.1f dBm", metrics.avgDbm),
                    modifier = Modifier.weight(1f)
                )
                StabilityStatPill(
                    label = stringResource(R.string.stability_jitter),
                    value = String.format(Locale.US, "±%.1f dBm", metrics.stdDevDbm),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StabilityStatPill(
                    label = stringResource(R.string.stability_min_max),
                    value = "${metrics.maxDbm} / ${metrics.minDbm} dBm",
                    modifier = Modifier.weight(1f)
                )
                StabilityStatPill(
                    label = stringResource(R.string.stability_samples),
                    value = stringResource(R.string.stability_samples_value, metrics.sampleCount, metrics.rangeDbm),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StabilityStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.3f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1
            )
        }
    }
}
