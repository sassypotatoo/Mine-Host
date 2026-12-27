package com.example.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

data class FaqEntry(
    val question: String,
    val answer: String,
)

data class LicenseEntry(
    val name: String,
    val license: String,
    val assetPath: String? = null,
)

/**
 * Local FAQ and third-party licence information for MineHost.
 * Content describes only features that exist in this app; no Anvil backend,
 * cloud-service or subscription behaviour is presented as available.
 */
object FaqLicensesContent {
    const val SEARCH_HINT = "Search for topics…"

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
            "Testing libraries (JUnit 4, Robolectric, MockK, Roborazzi, Coroutines Test)",
            "Eclipse Public License 1.0, MIT, Apache License 2.0",
        ),
        LicenseEntry(
            "Noto Sans font",
            "SIL Open Font License 1.1",
            assetPath = "licenses/ofl_noto_sans.txt",
        ),
        LicenseEntry(
            "Space Grotesk font",
            "SIL Open Font License 1.1",
            assetPath = "licenses/ofl_space_grotesk.txt",
        ),
        LicenseEntry(
            "NetherNet native library (libdatachannel)",
            "Mozilla Public License 2.0",
            assetPath = "licenses/libdatachannel.txt",
        ),
        LicenseEntry(
            "Pumpkin server engine notices",
            "GNU General Public License 3.0",
            assetPath = "licenses/pumpkin.txt",
        ),
        LicenseEntry(
            "Minecraft server engines and JARs obtained separately",
            "Governed by their own authors' licences; MineHost does not bundle third-party server software",
        ),
    )

    /** Case-insensitive FAQ search used by the FAQ & Help screen. Blank returns every entry. */
    fun matchingFaq(query: String): List<FaqEntry> {
        val q = query.trim()
        if (q.isEmpty()) return faqEntries
        return faqEntries.filter {
            it.question.contains(q, ignoreCase = true) || it.answer.contains(q, ignoreCase = true)
        }
    }

    /** Case-insensitive licence search used by the FAQ & Help screen. Blank returns every entry. */
    fun matchingLicenses(query: String): List<LicenseEntry> {
        val q = query.trim()
        if (q.isEmpty()) return licenseEntries
        return licenseEntries.filter {
            it.name.contains(q, ignoreCase = true) || it.license.contains(q, ignoreCase = true)
        }
    }
}

/**
 * Recreated Anvil FAQ (fragment_faq.xml + item_faq.xml) and licences (fragment_licenses.xml +
 * item_license.xml) screens combined into MineHost's single FAQ & Help route. Search filters
 * both lists; FAQ answers expand inline; licence rows with a real bundled asset expand to the
 * full licence text. Anvil's Discord support footer has no backend here and is omitted.
 */
@Composable
fun FaqLicensesScreen(onBack: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var expandedQuestion by remember { mutableStateOf<String?>(null) }
    var expandedLicense by remember { mutableStateOf<String?>(null) }

    val faqResults = FaqLicensesContent.matchingFaq(query)
    val licenseResults = FaqLicensesContent.matchingLicenses(query)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        AnvilTopBar(
            title = "FAQ & Help",
            subtitle = "Answers about how MineHost works locally",
            onBack = onBack,
        )
        SearchField(
            query = query,
            onQueryChange = { query = it },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 120.dp),
        ) {
            if (faqResults.isEmpty() && licenseResults.isEmpty()) {
                AnvilCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Text(
                        text = "No help topics match \"$query\".",
                        style = AnvilTextStyles.CardTitle,
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Try a different word, or clear the search to see every topic and licence.",
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                    )
                }
            }

            if (faqResults.isNotEmpty()) {
                SectionCaption("FREQUENTLY ASKED QUESTIONS")
                faqResults.forEach { entry ->
                    val expanded = expandedQuestion == entry.question
                    AnvilCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable {
                                    expandedQuestion = if (expanded) null else entry.question
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = entry.question,
                                style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                color = colors.contrast,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                            )
                            Icon(
                                painter = painterResource(
                                    if (expanded) R.drawable.anvil_ic_arrow_up else R.drawable.anvil_ic_arrow_down,
                                ),
                                contentDescription = if (expanded) "Collapse answer" else "Expand answer",
                                tint = colors.secondaryText,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (expanded) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.border),
                            )
                            Text(
                                text = entry.answer,
                                style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                color = colors.secondaryText,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }

            if (licenseResults.isNotEmpty()) {
                SectionCaption("THIRD-PARTY LICENCES")
                licenseResults.forEach { entry ->
                    val expandable = entry.assetPath != null
                    val expanded = expandable && expandedLicense == entry.name
                    AnvilCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .then(
                                    if (expandable) {
                                        Modifier.clickable {
                                            expandedLicense = if (expanded) null else entry.name
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                            ) {
                                Text(
                                    text = entry.name,
                                    style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                    color = colors.primaryText,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = entry.license,
                                    style = AnvilTextStyles.BodySmall,
                                    color = colors.secondaryText,
                                )
                            }
                            if (expandable) {
                                Icon(
                                    painter = painterResource(
                                        if (expanded) R.drawable.anvil_ic_arrow_up else R.drawable.anvil_ic_arrow_down,
                                    ),
                                    contentDescription = if (expanded) "Collapse licence text" else "Expand licence text",
                                    tint = colors.primaryText,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (expanded) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.border),
                            )
                            val licenseText = remember(expanded, entry.assetPath) {
                                entry.assetPath?.let { path ->
                                    runCatching {
                                        context.assets.open(path).bufferedReader().use { it.readText() }
                                    }.getOrNull()
                                }
                            }
                            if (licenseText != null) {
                                Text(
                                    text = licenseText,
                                    style = AnvilTextStyles.BodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                    ),
                                    color = colors.secondaryText,
                                    modifier = Modifier.padding(16.dp),
                                )
                            } else {
                                Text(
                                    text = "The licence text is not available in this build.",
                                    style = AnvilTextStyles.BodySmall,
                                    color = colors.danger,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCaption(text: String) {
    Text(
        text = text,
        style = AnvilTextStyles.SectionLabel.copy(fontSize = 10.sp, letterSpacing = 1.0.sp),
        color = AnvilThemeTokens.colors.secondaryText,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp),
    )
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = AnvilTextStyles.Body.copy(color = colors.primaryText),
        cursorBrush = SolidColor(colors.accent),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(shape)
                    .background(colors.card)
                    .border(1.dp, colors.border, shape)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_search),
                    contentDescription = null,
                    tint = colors.secondaryText,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = FaqLicensesContent.SEARCH_HINT,
                            style = AnvilTextStyles.Body,
                            color = colors.secondaryText,
                        )
                    }
                    innerTextField()
                }
            }
        },
    )
}
