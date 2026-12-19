package com.example.ui.screens.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.item
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.theme.*

/**
 * BenchmarkResultScreen — benchmark result UI with grades S/A/B/C/D + hostscore,
 * ported from Anvil MC's BenchmarkResultFragment.
 *
 * Displays CPU/RAM/Storage/World/TPS measurements with a letter grade and
 * "faster than" percentile / global rank.
 */
@Composable
fun BenchmarkResultScreen(
    onBack: () -> Unit,
    cpuScore: Int = 85,
    ramScore: Int = 72,
    storageScore: Int = 90,
    worldScore: Int = 68,
    tpsScore: Int = 95,
    overallGrade: String = "A",
    fasterThanPercent: Int = 78,
    globalRank: Int = 1240
) {
    val gradeColor = remember {
        when (overallGrade) {
            "S" -> MineHostGreen
            "A" -> Color(0xFF4CAF50)
            "B" -> MineHostYellow
            "C" -> MineHostOrange
            "D" -> MineHostRed
            else -> MineHostTextSecondary
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MineHostBackgroundTop)
            .padding(horizontal = 16.dp)
    ) {
        MineHostBrandHeader(compact = true, showBack = true, onBack = onBack)

        Spacer(Modifier.height(24.dp))

        // Overall Grade Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        "Benchmark Result",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MineHostTextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Your server's performance has been measured.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        overallGrade,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = gradeColor
                        )
                    )
                    Text(
                        "Faster than $fasterThanPercent% of hosts",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = gradeColor
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Global Rank
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color.White
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        "Global Rank",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = MineHostTextSecondary
                        )
                    )
                    Text(
                        "#$globalRank",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = MineHostTextPrimary
                        )
                    )
                }

                Box(
                    modifier = Modifier.size(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = MineHostBlue,
                        strokeWidth = 4.dp
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // Metric Cards
        Text(
            "Measurements",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = MineHostTextPrimary,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 0.dp)
        ) {
            item { BenchmarkMetricCard("CPU", cpuScore, Icons.Outlined.Speed) }
            item { BenchmarkMetricCard("RAM", ramScore, Icons.Outlined.Memory) }
            item { BenchmarkMetricCard("Storage", storageScore, Icons.Outlined.DriveFileRenameOutline) }
            item { BenchmarkMetricCard("World Gen", worldScore, Icons.Outlined.Terrain) }
            item { BenchmarkMetricCard("TPS", tpsScore, Icons.Outlined.Timer) }
            item { BenchmarkMetricCard("Overall", if (overallGrade == "S") 100 else 85, Icons.Outlined.Flag) }
        }

        Spacer(Modifier.height(24.dp))

        // Recommendations
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color.White
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Recommendations",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MineHostTextPrimary
                )

                BenchmarkRecommendationRow(
                    icon = Icons.Outlined.Memory,
                    text = "Allocate more RAM to improve world generation performance.",
                    level = "info"
                )
                BenchmarkRecommendationRow(
                    icon = Icons.Outlined.Tune,
                    text = "Optimize view distance to reduce CPU load.",
                    level = "info"
                )
                BenchmarkRecommendationRow(
                    icon = Icons.Outlined.RocketLaunch,
                    text = "Your server is ready for public players.",
                    level = "success"
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BenchmarkMetricCard(
    label: String,
    score: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    val scoreColor = when {
        score >= 90 -> MineHostGreen
        score >= 75 -> Color(0xFF4CAF50)
        score >= 60 -> MineHostYellow
        else -> MineHostRed
    }

    Card(
        modifier = Modifier.fillMaxWidth().height(110.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MineHostTextSecondary
                    )
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "$score",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = scoreColor
                    )
                )
            }

            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = scoreColor
                )
            }
        }
    }
}

@Composable
private fun BenchmarkRecommendationRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    level: String
) {
    val levelColor = when (level) {
        "success" -> MineHostGreen
        "warning" -> MineHostOrange
        else -> MineHostBlue
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = levelColor
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MineHostTextPrimary
        )
    }
}
