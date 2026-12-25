package com.example.ui.screens.tools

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.performance.BenchmarkRecommendation
import com.example.performance.BenchmarkRecommendationLevel
import com.example.performance.LocalBenchmark
import com.example.performance.LocalBenchmarkResult
import com.example.performance.formatByteRate
import com.example.performance.formatByteSize
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.theme.MineHostBackgroundTop
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.MineHostGreen
import com.example.ui.theme.MineHostOrange
import com.example.ui.theme.MineHostRed
import com.example.ui.theme.MineHostTextPrimary
import com.example.ui.theme.MineHostTextSecondary
import com.example.ui.theme.MineHostYellow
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

private sealed interface BenchmarkUiState {
    data object Running : BenchmarkUiState
    data class Completed(val result: LocalBenchmarkResult) : BenchmarkUiState
    data class Failed(val message: String) : BenchmarkUiState
}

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
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<BenchmarkUiState>(BenchmarkUiState.Running) }

    LaunchedEffect(activeRunner, attempt) {
        state = BenchmarkUiState.Running
        state = try {
            BenchmarkUiState.Completed(activeRunner.measure())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            BenchmarkUiState.Failed(error.message ?: "Local benchmark failed")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MineHostBackgroundTop)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        MineHostBrandHeader(compact = true, showBack = true, onBack = onBack)
        Spacer(Modifier.height(20.dp))

        when (val current = state) {
            is BenchmarkUiState.Running -> BenchmarkRunningCard()
            is BenchmarkUiState.Failed -> BenchmarkFailedCard(
                message = current.message,
                onRetry = { attempt += 1 },
            )
            is BenchmarkUiState.Completed -> BenchmarkContent(
                result = current.result,
                onRerun = { attempt += 1 },
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BenchmarkRunningCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(color = MineHostBlue)
            Text(
                "Measuring this device",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MineHostTextPrimary,
            )
            Text(
                "Running local CPU, RAM and storage measurements. This can take a few seconds.",
                style = MaterialTheme.typography.bodySmall,
                color = MineHostTextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun BenchmarkFailedCard(
    message: String,
    onRetry: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Benchmark failed",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MineHostTextPrimary,
            )
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MineHostTextSecondary,
            )
            Button(onClick = onRetry) { Text("Try again") }
        }
    }
}

@Composable
private fun BenchmarkContent(
    result: LocalBenchmarkResult,
    onRerun: () -> Unit,
) {
    val gradeColor = when (result.overallGrade) {
        "A" -> MineHostGreen
        "B" -> Color(0xFF4CAF50)
        "C" -> MineHostYellow
        else -> MineHostRed
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Local Benchmark",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MineHostTextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Local score ${result.overallScore}/100. Scores compare this device against fixed local reference thresholds, not other hosts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MineHostTextSecondary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    result.overallGrade,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = gradeColor,
                    ),
                )
                Text(
                    "Grade",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = gradeColor,
                    ),
                )
            }
        }
    }

    Spacer(Modifier.height(20.dp))

    Text(
        "Measurements",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
        color = MineHostTextPrimary,
        modifier = Modifier.padding(bottom = 12.dp),
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.weight(1f)) {
            BenchmarkMetricCard(
                label = "CPU",
                value = result.cpuScore.toString(),
                detail = "${formatByteRate(result.cpuBytesPerSecond)} SHA-256",
                score = result.cpuScore,
                icon = Icons.Outlined.Speed,
            )
        }
        Box(Modifier.weight(1f)) {
            BenchmarkMetricCard(
                label = "RAM",
                value = result.ramScore?.toString() ?: "—",
                detail = "${formatByteSize(result.ramAvailableBytes)} free of ${formatByteSize(result.ramTotalBytes)}",
                score = result.ramScore,
                icon = Icons.Outlined.Memory,
            )
        }
    }

    Spacer(Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.weight(1f)) {
            BenchmarkMetricCard(
                label = "Storage speed",
                value = result.storageScore?.toString() ?: "—",
                detail = "R ${formatByteRate(result.storageReadBytesPerSecond)} · W ${formatByteRate(result.storageWriteBytesPerSecond)}",
                score = result.storageScore,
                icon = Icons.Outlined.DriveFileRenameOutline,
            )
        }
        Box(Modifier.weight(1f)) {
            BenchmarkMetricCard(
                label = "Storage free",
                value = formatByteSize(result.storageAvailableBytes),
                detail = "of ${formatByteSize(result.storageTotalBytes)} total",
                score = null,
                icon = Icons.Outlined.Storage,
            )
        }
    }

    Spacer(Modifier.height(20.dp))

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Not measured",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MineHostTextPrimary,
            )
            result.unavailableNotes.forEach { note ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MineHostTextSecondary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MineHostTextSecondary,
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(16.dp))

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Observations",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MineHostTextPrimary,
            )
            result.recommendations.forEach { recommendation ->
                BenchmarkRecommendationRow(recommendation)
            }
        }
    }

    Spacer(Modifier.height(16.dp))

    Button(
        onClick = onRerun,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Run again")
    }
}

@Composable
private fun BenchmarkMetricCard(
    label: String,
    value: String,
    detail: String,
    score: Int?,
    icon: ImageVector,
) {
    val valueColor = when {
        score == null -> MineHostTextPrimary
        score >= 80 -> MineHostGreen
        score >= 65 -> Color(0xFF4CAF50)
        score >= 50 -> MineHostYellow
        else -> MineHostRed
    }

    Card(
        modifier = Modifier.fillMaxWidth().height(126.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MineHostTextSecondary,
                    ),
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = valueColor,
                )
            }
            Text(
                value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = valueColor,
                ),
            )
            Text(
                detail,
                style = MaterialTheme.typography.labelSmall,
                color = MineHostTextSecondary,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun BenchmarkRecommendationRow(recommendation: BenchmarkRecommendation) {
    val levelColor = when (recommendation.level) {
        BenchmarkRecommendationLevel.SUCCESS -> MineHostGreen
        BenchmarkRecommendationLevel.WARNING -> MineHostOrange
        BenchmarkRecommendationLevel.INFO -> MineHostBlue
    }
    val icon = when (recommendation.level) {
        BenchmarkRecommendationLevel.SUCCESS -> Icons.Outlined.Flag
        BenchmarkRecommendationLevel.WARNING -> Icons.Outlined.Info
        BenchmarkRecommendationLevel.INFO -> Icons.Outlined.Info
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = levelColor,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = recommendation.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MineHostTextPrimary,
        )
    }
}
