package com.example.ui.screens.tools

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.performance.BenchmarkRecommendation
import com.example.performance.BenchmarkRecommendationLevel
import com.example.performance.LocalBenchmark
import com.example.performance.LocalBenchmarkResult
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilChip
import com.example.ui.components.AnvilIconContainer
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.components.AnvilSecondaryButton
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs a real local device benchmark. CPU hashing throughput, available RAM,
 * storage capacity and cache write/read throughput are measured on-device.
 * TPS, world generation and global ranking are reported as unavailable instead of fabricated.
 */
fun interface LocalBenchmarkRunner {
    suspend fun measure(): LocalBenchmarkResult
}

private enum class BenchmarkPhase { INTRO, RUNNING, RESULT, ERROR }

@Composable
fun BenchmarkResultScreen(
    onBack: () -> Unit,
    runner: LocalBenchmarkRunner? = null,
) {
    val context = LocalContext.current
    val activeRunner = remember(context, runner) {
        runner ?: LocalBenchmarkRunner {
            withContext(Dispatchers.Default) {
                LocalBenchmark(context.applicationContext).run()
            }
        }
    }
    val deviceModel = remember { Build.MODEL }
    var attempt by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf(BenchmarkPhase.INTRO) }
    var completed by remember { mutableStateOf<LocalBenchmarkResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(activeRunner, attempt, running) {
        if (!running) return@LaunchedEffect
        phase = BenchmarkPhase.RUNNING
        try {
            completed = activeRunner.measure()
            phase = BenchmarkPhase.RESULT
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            errorMessage = BenchmarkPresentation.errorMessage(error.message)
            phase = BenchmarkPhase.ERROR
        } finally {
            running = false
        }
    }

    val startRun = {
        errorMessage = null
        phase = BenchmarkPhase.RUNNING
        running = true
        attempt += 1
    }
    val cancelRun = {
        running = false
        phase = BenchmarkPhase.INTRO
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AnvilThemeTokens.colors.background),
    ) {
        AnvilTopBar(
            title = BenchmarkPresentation.TITLE,
            onBack = onBack,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (phase) {
                BenchmarkPhase.INTRO -> BenchmarkIntro(onStart = startRun)
                BenchmarkPhase.RUNNING -> BenchmarkRunning(onCancel = cancelRun)
                BenchmarkPhase.ERROR -> BenchmarkError(
                    message = errorMessage ?: BenchmarkPresentation.ERROR_TITLE,
                    onRetry = startRun,
                    onBack = onBack,
                )
                BenchmarkPhase.RESULT -> {
                    val result = completed
                    if (result != null) {
                        BenchmarkResultContent(
                            result = result,
                            deviceModel = deviceModel,
                            onRerun = startRun,
                            onDone = onBack,
                        )
                    } else {
                        BenchmarkError(
                            message = BenchmarkPresentation.ERROR_TITLE,
                            onRetry = startRun,
                            onBack = onBack,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BenchmarkIntro(onStart: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 32.dp),
    ) {
        Text(
            text = BenchmarkPresentation.INTRO_TITLE,
            style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 24.sp, lineHeight = 30.sp),
            color = colors.primaryText,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = BenchmarkPresentation.INTRO_SUBTITLE,
            style = AnvilTextStyles.Body,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = BenchmarkPresentation.INTRO_DESC,
            style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 21.sp),
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = BenchmarkPresentation.INTRO_CREDIT,
            style = AnvilTextStyles.BodySmall,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(24.dp))
        Text(
            text = BenchmarkPresentation.INTRO_MEASURE_LABEL,
            style = AnvilTextStyles.SectionLabel.copy(fontSize = 12.sp, letterSpacing = 0.96.sp),
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(14.dp))

        BenchmarkMeasureRow(
            iconRes = R.drawable.anvil_ic_bench_cpu,
            containerColor = colors.highlightTint,
            tint = colors.highlight,
            title = BenchmarkPresentation.MEASURE_CPU_TITLE,
            description = BenchmarkPresentation.MEASURE_CPU_DESC,
        )
        BenchmarkMeasureRow(
            iconRes = R.drawable.anvil_ic_bench_storage,
            containerColor = colors.setupBlueTint,
            tint = colors.setupBlue,
            title = BenchmarkPresentation.MEASURE_STORAGE_TITLE,
            description = BenchmarkPresentation.MEASURE_STORAGE_DESC,
        )
        BenchmarkMeasureRow(
            iconRes = R.drawable.anvil_ic_bench_world,
            containerColor = colors.gold.copy(alpha = 0.22f),
            tint = colors.gold,
            title = BenchmarkPresentation.MEASURE_WORLD_TITLE,
            description = BenchmarkPresentation.MEASURE_WORLD_DESC,
        )
        BenchmarkMeasureRow(
            iconRes = R.drawable.anvil_ic_bench_tps,
            containerColor = colors.setupPurpleTint,
            tint = colors.setupPurple,
            title = BenchmarkPresentation.MEASURE_TPS_TITLE,
            description = BenchmarkPresentation.MEASURE_TPS_DESC,
        )

        AnvilCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_info),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = colors.secondaryText,
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    text = BenchmarkPresentation.INTRO_NOTE,
                    style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = colors.secondaryText,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        AnvilPrimaryButton(
            text = BenchmarkPresentation.INTRO_START,
            onClick = onStart,
            leadingIconRes = R.drawable.anvil_ic_play_solid,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BenchmarkMeasureRow(
    iconRes: Int,
    containerColor: Color,
    tint: Color,
    title: String,
    description: String,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnvilIconContainer(
            iconRes = iconRes,
            size = 48.dp,
            corner = 12.dp,
            iconSize = 24.dp,
            containerColor = containerColor,
            tint = tint,
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp),
                color = colors.primaryText,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = colors.secondaryText,
            )
        }
    }
}

@Composable
private fun BenchmarkRunning(onCancel: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 24.dp),
    ) {
        Text(
            text = BenchmarkPresentation.RUNNING_TITLE,
            style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 24.sp, lineHeight = 30.sp),
            color = colors.primaryText,
        )
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                color = colors.accent,
                strokeWidth = 3.dp,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = BenchmarkPresentation.RUNNING_TASK,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 20.sp, lineHeight = 25.sp),
                color = colors.primaryText,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = BenchmarkPresentation.RUNNING_EXPLAIN,
            style = AnvilTextStyles.Body,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = BenchmarkPresentation.RUNNING_SUBTITLE,
            style = AnvilTextStyles.BodySmall,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(20.dp))
        AnvilCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_info),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp).padding(top = 2.dp),
                    tint = colors.secondaryText,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = BenchmarkPresentation.RUNNING_INFO,
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        TextButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = BenchmarkPresentation.CANCEL,
                style = AnvilTextStyles.CardTitle,
                color = colors.secondaryText,
            )
        }
    }
}

@Composable
private fun BenchmarkError(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.anvil_ic_warning),
            contentDescription = null,
            modifier = Modifier.size(36.dp),
            tint = colors.warn,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = BenchmarkPresentation.ERROR_TITLE,
            style = AnvilTextStyles.CardTitle.copy(fontSize = 18.sp, lineHeight = 24.sp),
            color = colors.primaryText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = AnvilTextStyles.Body,
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        AnvilPrimaryButton(
            text = "Try again",
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        AnvilSecondaryButton(
            text = "Back",
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BenchmarkResultContent(
    result: LocalBenchmarkResult,
    deviceModel: String,
    onRerun: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val tier = BenchmarkPresentation.tierFor(result.overallScore)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 32.dp),
    ) {
        // recovered privateBanner
        AnvilCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = BenchmarkPresentation.PRIVATE_BANNER,
                style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = colors.secondaryText,
            )
        }

        // recovered rankCard structure, repurposed for the honest local score
        AnvilCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.Transparent,
            contentPadding = PaddingValues(20.dp),
        ) {
            Text(
                text = BenchmarkPresentation.LOCAL_SCORE_LABEL,
                style = AnvilTextStyles.SectionLabel.copy(fontSize = 12.sp, letterSpacing = 0.6.sp),
                color = colors.accent,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = result.overallScore.toString(),
                    style = AnvilTextStyles.Hero.copy(fontSize = 48.sp, lineHeight = 52.sp),
                    color = colors.primaryText,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = BenchmarkPresentation.LOCAL_SCORE_OF,
                    style = AnvilTextStyles.CardTitle.copy(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 20.sp),
                    color = colors.secondaryText,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.border),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(BenchmarkPresentation.clampScore(result.overallScore) / 100f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.accent),
                )
            }
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.border),
            )
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = BenchmarkPresentation.deviceLabel(deviceModel),
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 18.sp, lineHeight = 24.sp),
                        color = colors.primaryText,
                        maxLines = 2,
                    )
                    Text(
                        text = BenchmarkPresentation.YOUR_DEVICE,
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = result.overallGrade,
                        style = AnvilTextStyles.Hero.copy(fontSize = 26.sp, lineHeight = 30.sp),
                        color = colors.primaryText,
                    )
                    Text(
                        text = BenchmarkPresentation.LOCAL_GRADE_LABEL,
                        style = AnvilTextStyles.SectionLabel.copy(fontSize = 11.sp, letterSpacing = 0.55.sp),
                        color = colors.secondaryText,
                    )
                }
            }
        }

        // recovered score breakdown using item_benchmark_metric styling
        Spacer(Modifier.height(28.dp))
        Text(
            text = BenchmarkPresentation.SCORE_BREAKDOWN,
            style = AnvilTextStyles.SectionLabel.copy(fontSize = 13.sp, letterSpacing = 0.65.sp),
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(14.dp))
        BenchmarkPresentation.breakdown(result).forEach { row ->
            BenchmarkMetricRow(row)
        }

        // recovered tier card
        AnvilCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(70.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tier.letter,
                        style = AnvilTextStyles.Hero.copy(fontSize = 30.sp, lineHeight = 34.sp),
                        color = Color.Black,
                    )
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = BenchmarkPresentation.YOU_LANDED_IN,
                        style = AnvilTextStyles.SectionLabel.copy(fontSize = 11.sp, letterSpacing = 0.55.sp),
                        color = colors.secondaryText,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = BenchmarkPresentation.tierName(tier),
                        style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 22.sp, lineHeight = 28.sp),
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tier.description,
                        style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = colors.secondaryText,
                    )
                }
            }
        }

        // recovered THE LADDER using item_benchmark_ladder styling
        Spacer(Modifier.height(28.dp))
        Text(
            text = BenchmarkPresentation.THE_LADDER,
            style = AnvilTextStyles.SectionLabel.copy(fontSize = 13.sp, letterSpacing = 0.65.sp),
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(14.dp))
        BenchmarkPresentation.ladder().forEach { ladderTier ->
            BenchmarkLadderRow(
                ladderTier = ladderTier,
                isCurrent = ladderTier == tier,
            )
            Spacer(Modifier.height(10.dp))
        }

        // honest not-measured notes
        Spacer(Modifier.height(8.dp))
        Text(
            text = BenchmarkPresentation.NOT_MEASURED,
            style = AnvilTextStyles.SectionLabel.copy(fontSize = 13.sp, letterSpacing = 0.65.sp),
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(12.dp))
        AnvilCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(16.dp),
        ) {
            result.unavailableNotes.forEach { note ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_info),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp).padding(top = 2.dp),
                        tint = colors.secondaryText,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = note,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                        color = colors.secondaryText,
                    )
                }
            }
        }

        // observations / recommendations
        Spacer(Modifier.height(24.dp))
        Text(
            text = BenchmarkPresentation.OBSERVATIONS,
            style = AnvilTextStyles.SectionLabel.copy(fontSize = 13.sp, letterSpacing = 0.65.sp),
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(12.dp))
        AnvilCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(16.dp),
        ) {
            result.recommendations.forEach { recommendation ->
                BenchmarkRecommendationRow(recommendation)
            }
        }

        Spacer(Modifier.height(24.dp))
        AnvilSecondaryButton(
            text = BenchmarkPresentation.RUN_AGAIN,
            onClick = onRerun,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        AnvilPrimaryButton(
            text = BenchmarkPresentation.DONE,
            onClick = onDone,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BenchmarkMetricRow(row: BenchmarkBreakdownRow) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = row.title,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 16.sp, lineHeight = 21.sp),
                color = colors.primaryText,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = row.scoreText,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 16.sp, lineHeight = 21.sp),
                color = colors.primaryText,
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(colors.border),
        ) {
            val fraction = ((row.score ?: 0).coerceIn(0, 100)) / 100f
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.accent),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val chip = row.chipLabel
            if (chip != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (row.chipGood) Color(0xFF15301F) else Color(0xFF3A2A12))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = chip,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                        color = if (row.chipGood) colors.accent else Color(0xFFF0A53E),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = row.detail,
                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = colors.secondaryText,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun BenchmarkLadderRow(
    ladderTier: BenchmarkTier,
    isCurrent: Boolean,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = ladderTier.letter,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 20.sp, lineHeight = 24.sp),
                color = Color.Black,
            )
        }
        Spacer(Modifier.width(14.dp))
        AnvilCard(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            containerColor = colors.card,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnvilChip(
                    text = BenchmarkPresentation.tierName(ladderTier),
                    selected = false,
                    containerColor = colors.cardTinted,
                    borderColor = colors.cardTinted,
                )
                if (isCurrent) {
                    AnvilChip(
                        text = BenchmarkPresentation.YOU_CHIP,
                        selected = false,
                        containerColor = colors.accent,
                        borderColor = colors.accent,
                        textColor = colors.background,
                    )
                }
            }
        }
    }
}

@Composable
private fun BenchmarkRecommendationRow(recommendation: BenchmarkRecommendation) {
    val colors = AnvilThemeTokens.colors
    val levelColor = when (recommendation.level) {
        BenchmarkRecommendationLevel.SUCCESS -> colors.accent
        BenchmarkRecommendationLevel.WARNING -> colors.warn
        BenchmarkRecommendationLevel.INFO -> colors.setupBlue
    }
    val iconRes = when (recommendation.level) {
        BenchmarkRecommendationLevel.SUCCESS -> R.drawable.anvil_ic_check_circle
        BenchmarkRecommendationLevel.WARNING -> R.drawable.anvil_ic_warning
        BenchmarkRecommendationLevel.INFO -> R.drawable.anvil_ic_info
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = levelColor,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = recommendation.text,
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 19.sp),
            color = colors.primaryText,
        )
    }
}
