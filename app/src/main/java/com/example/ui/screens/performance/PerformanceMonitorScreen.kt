package com.example.ui.screens.performance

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainViewModel
import com.example.R
import com.example.data.RuntimeMetrics
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilChip
import com.example.ui.components.AnvilHistoryChart
import com.example.ui.components.AnvilIconContainer
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

@Composable
fun PerformanceMonitorScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    serverId: String? = null,
) {
    val colors = AnvilThemeTokens.colors
    val selectedServerId by viewModel.selectedServerId.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val metricsByServer by viewModel.metricsByServer.collectAsState()
    val metricsHistoryByServer by viewModel.metricsHistoryByServer.collectAsState()
    val health by viewModel.health.collectAsState()
    val recommendations by viewModel.recommendations.collectAsState()

    val ownerId = serverId ?: selectedServerId
    val profile = profiles.firstOrNull { it.id == ownerId }
    val metrics = ownerId?.let { metricsByServer[it] } ?: RuntimeMetrics()
    val history = ownerId?.let { metricsHistoryByServer[it] }.orEmpty()

    LaunchedEffect(ownerId) {
        if (serverId != null) viewModel.selectServer(serverId)
    }

    var selectedRange by remember { mutableStateOf(PerformanceRange.THIRTY_MINUTES) }
    var selectedMetric by remember { mutableStateOf(PerformanceMetric.CPU) }
    val nowMillis = remember(history, selectedRange, selectedMetric) { System.currentTimeMillis() }
    val points = remember(history, selectedMetric, selectedRange, nowMillis) {
        PerformancePresentation.rangePoints(history, selectedMetric, selectedRange, nowMillis)
    }
    val stats = remember(points) { PerformancePresentation.stats(points) }
    val emptyText = remember(points) { PerformancePresentation.chartEmptyText(points) }
    val hasGaps = remember(points) { PerformancePresentation.hasGaps(points) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        AnvilTopBar(
            title = profile?.name ?: "Performance",
            subtitle = "Performance monitor",
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            // recovered sheet_performance header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 8.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnvilIconContainer(
                    iconRes = R.drawable.anvil_ic_monitor,
                    size = 52.dp,
                    corner = 12.dp,
                    iconSize = 26.dp,
                    containerColor = colors.cardTinted,
                    tint = colors.accent,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Performance",
                        style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 20.sp),
                        color = colors.contrast,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = PerformancePresentation.subtitle(profile?.name, metrics.uptimeMillis),
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                        maxLines = 1,
                    )
                }
            }

            // recovered perfRangePills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PerformanceRange.entries.forEach { range ->
                    AnvilChip(
                        text = range.label,
                        selected = range == selectedRange,
                        onClick = { selectedRange = range },
                    )
                }
            }

            // recovered perfTilesRow1 + perfTilesRow2 (item_performance_tile)
            PerformanceMetric.entries.toList().chunked(2).forEachIndexed { index, rowMetrics ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = if (index == 0) 0.dp else 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowMetrics.forEach { metric ->
                        val tilePoints = remember(history, metric, selectedRange, nowMillis) {
                            PerformancePresentation.rangePoints(history, metric, selectedRange, nowMillis)
                        }
                        PerformanceTile(
                            metric = metric,
                            value = PerformancePresentation.tileValue(tilePoints, metric),
                            selected = metric == selectedMetric,
                            onClick = { selectedMetric = metric },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // recovered chart card + item_performance_stat row
            AnvilCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp),
                shape = RoundedCornerShape(12.dp),
                containerColor = colors.card,
                borderColor = colors.border,
                contentPadding = PaddingValues(start = 14.dp, end = 10.dp, top = 14.dp, bottom = 14.dp),
            ) {
                Text(
                    text = selectedMetric.chartTitle,
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
                    color = colors.contrast,
                    maxLines = 1,
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 4.dp)
                        .height(190.dp),
                ) {
                    AnvilHistoryChart(
                        points = points,
                        rangeStartMillis = nowMillis - selectedRange.windowMillis,
                        rangeEndMillis = nowMillis,
                        formatValue = { value -> PerformancePresentation.formatMetric(selectedMetric, value) },
                        emptyText = emptyText,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (hasGaps) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = PerformancePresentation.GAPS,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 4.dp),
                ) {
                    PerformanceStat.entries.forEach { stat ->
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stat.label,
                                style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                                color = colors.secondaryText,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = PerformancePresentation.statValue(stats, selectedMetric, stat),
                                style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp, lineHeight = 19.sp),
                                color = colors.contrast,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // MineHost extensions retained below the recovered performance sheet content.
            AnvilCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp),
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Health",
                            style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp),
                            color = colors.primaryText,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Live process ID: ${metrics.processId ?: "—"}",
                            style = AnvilTextStyles.BodySmall,
                            color = colors.secondaryText,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = health.score.toString(),
                            style = AnvilTextStyles.CardTitle.copy(fontSize = 20.sp, lineHeight = 24.sp),
                            color = if (health.score >= 80) colors.accent else colors.warn,
                        )
                        Text(
                            text = "Health score",
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                            color = colors.secondaryText,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (health.warnings.isEmpty()) "All systems operational" else health.warnings.joinToString("\n"),
                    style = AnvilTextStyles.BodySmall,
                    color = if (health.warnings.isEmpty()) colors.secondaryText else colors.warn,
                )
            }

            AnvilCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp),
                contentPadding = PaddingValues(14.dp),
            ) {
                Text(
                    text = "Optimization Insights",
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp),
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(6.dp))
                if (recommendations.isEmpty()) {
                    Text(
                        text = "No recommendations yet. Start the server to collect more information.",
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                    )
                } else {
                    recommendations.forEach { recommendation ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.anvil_ic_info),
                                contentDescription = null,
                                modifier = Modifier.width(16.dp).height(16.dp).padding(top = 1.dp),
                                tint = colors.secondaryText,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = recommendation,
                                style = AnvilTextStyles.BodySmall,
                                color = colors.primaryText,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PerformanceTile(
    metric: PerformanceMetric,
    value: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val iconRes = when (metric) {
        PerformanceMetric.CPU -> R.drawable.anvil_ic_bench_cpu
        PerformanceMetric.RAM -> R.drawable.anvil_ic_memory
        PerformanceMetric.TPS -> R.drawable.anvil_ic_bench_tps
        PerformanceMetric.PLAYERS -> R.drawable.anvil_ic_lucide_users
    }
    AnvilCard(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        containerColor = if (selected) colors.cardTinted else colors.card,
        borderColor = if (selected) colors.accent else colors.border,
        borderWidth = if (selected) 1.5.dp else 1.dp,
        contentPadding = PaddingValues(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.width(14.dp).height(14.dp),
                tint = colors.secondaryText,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = metric.label,
                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 15.sp),
                color = colors.secondaryText,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = AnvilTextStyles.CardTitle.copy(fontSize = 22.sp, lineHeight = 26.sp),
            color = colors.contrast,
            maxLines = 1,
        )
    }
}
