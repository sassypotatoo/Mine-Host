package com.example.ui.screens.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.GlassCard
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.components.MineHostScreen
import com.example.ui.components.MineHostPageTitle
import com.example.ui.components.SectionTitle
import com.example.ui.theme.MineHostDivider
import com.example.ui.theme.MineHostTextPrimary
import com.example.ui.theme.MineHostTextSecondary

data class FaqEntry(
    val question: String,
    val answer: String,
)

data class LicenseEntry(
    val name: String,
    val license: String,
)

/**
 * Local FAQ and third-party licence information for MineHost.
 * Content describes only features that exist in this app; no Anvil backend,
 * cloud-service or subscription behaviour is presented as available.
 */
object FaqLicensesContent {
    val faqEntries: List<FaqEntry> = listOf(
        FaqEntry(
            question = "What can MineHost run?",
            answer = "MineHost hosts Minecraft servers directly on this Android device using its " +
                "native runtime and verified server engines. Engines without a verified publisher " +
                "checksum require manual JAR and SHA-256 verification before a profile is created.",
        ),
        FaqEntry(
            question = "Where are my server files stored?",
            answer = "Server worlds, configuration files, backups and plugins stay in MineHost's " +
                "internal app storage on this device. You can browse, preview, share or back up " +
                "those files locally without uploading them.",
        ),
        FaqEntry(
            question = "How do I share a file?",
            answer = "Open a server's Files screen and choose Share. MineHost exposes only its " +
                "declared server and export directories through its FileProvider, and other apps " +
                "receive read-only access to that single file.",
        ),
        FaqEntry(
            question = "How do engine updates work?",
            answer = "MineHost checks configured release sources, validates downloaded artifacts " +
                "and records verification results locally. Automatic checks can be disabled in " +
                "App settings, and failed checks or downloads are reported as failures rather " +
                "than replaced with placeholder data.",
        ),
        FaqEntry(
            question = "How does the benchmark work?",
            answer = "The local benchmark measures real CPU hashing throughput, available RAM, " +
                "storage capacity and cache read/write throughput on this device. TPS and world " +
                "generation require a running Minecraft server, and global ranks require an " +
                "online comparison service, so those values are shown as not measured.",
        ),
        FaqEntry(
            question = "Are accounts or cloud services required?",
            answer = "No. Server profiles and preferences are local. Optional account sign-in " +
                "uses the configured authentication provider and is not needed to create, " +
                "start or manage a local server.",
        ),
        FaqEntry(
            question = "How do backups work?",
            answer = "Backups are created and restored on this device. MineHost does not upload " +
                "worlds automatically; you choose when to create, restore or delete a backup.",
        ),
        FaqEntry(
            question = "How can I diagnose a server problem?",
            answer = "Open a server's Health, Crash analysis, Activity or Performance tools. " +
                "These screens read real runtime state, logs, metrics and device health from " +
                "the local server process.",
        ),
    )

    val licenseEntries: List<LicenseEntry> = listOf(
        LicenseEntry("Kotlin standard library and kotlinx.coroutines", "Apache License 2.0"),
        LicenseEntry(
            "AndroidX libraries (Compose, Navigation, Lifecycle, WorkManager, CameraX, DataStore, DocumentFile)",
            "Apache License 2.0",
        ),
        LicenseEntry("Material Components and Material Icons", "Apache License 2.0"),
        LicenseEntry("OkHttp and MockWebServer", "Apache License 2.0"),
        LicenseEntry("Moshi", "Apache License 2.0"),
        LicenseEntry("Coil", "Apache License 2.0"),
        LicenseEntry("Accompanist", "Apache License 2.0"),
        LicenseEntry("SnakeYAML", "Apache License 2.0"),
        LicenseEntry("Apache Commons Compress", "Apache License 2.0"),
        LicenseEntry("XZ for Java", "Public Domain"),
        LicenseEntry(
            "Google Play services, Firebase and Billing client libraries, where included",
            "Google APIs Terms of Service and Android Software Development Kit License",
        ),
        LicenseEntry(
            "Testing libraries (JUnit 4, Robolectric, MockK, Roborazzi, Coroutines Test)",
            "Eclipse Public License 1.0, MIT, Apache License 2.0",
        ),
        LicenseEntry(
            "Minecraft server engines and JARs obtained separately",
            "Governed by their own authors' licences; MineHost does not bundle third-party server software",
        ),
    )
}

@Composable
fun FaqLicensesScreen(onBack: () -> Unit) {
    var expandedFaqIndex by remember { mutableIntStateOf(-1) }

    MineHostScreen(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)) {
        MineHostBrandHeader(
            showBack = true,
            onBack = onBack,
            compact = true,
            showProfile = false,
            showNotifications = false,
        )
        MineHostPageTitle(
            title = "FAQ & Licences",
            subtitle = "Answers about how MineHost works locally, and the licences of the libraries it uses.",
        )

        SectionTitle("Frequently asked questions")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                FaqLicensesContent.faqEntries.forEachIndexed { index, entry ->
                    val expanded = expandedFaqIndex == index
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expandedFaqIndex = if (expanded) -1 else index
                            }
                            .padding(vertical = 12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = entry.question,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MineHostTextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (expanded) "Collapse answer" else "Expand answer",
                                tint = MineHostTextSecondary,
                            )
                        }
                        if (expanded) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = entry.answer,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MineHostTextSecondary,
                            )
                        }
                    }
                    if (index != FaqLicensesContent.faqEntries.lastIndex) {
                        HorizontalDivider(color = MineHostDivider)
                    }
                }
            }
        }

        SectionTitle("Third-party licences")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FaqLicensesContent.licenseEntries.forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MineHostTextPrimary,
                        )
                        Text(
                            text = entry.license,
                            style = MaterialTheme.typography.bodySmall,
                            color = MineHostTextSecondary,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}
