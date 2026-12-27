package com.example.ui.onboarding

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.auth.AuthState
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilChip
import com.example.ui.components.AnvilGoogleButton
import com.example.ui.components.AnvilIconContainer
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.components.AnvilSecondaryButton
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.launch

/**
 * Recreates Anvil's three-page onboarding pager (fragment_onboarding.xml + page 1/2/3 layouts)
 * with the recovered progress track, step label, back/next controls and account page.
 *
 * The preview cards on pages 1-3 are explicitly labelled design previews; they are not backed by
 * a server and never report live runtime state. Account page wiring uses MineHost's real Supabase
 * Google OAuth; email sign-up/login remain unavailable in this build and are shown honestly.
 */
@Composable
fun OnboardingScreen(
    authState: AuthState,
    onGoogleSignIn: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val pagerState = rememberPagerState(initialPage = OnboardingPresentation.PAGE_WELCOME) {
        OnboardingPresentation.PAGE_COUNT
    }
    val scope = rememberCoroutineScope()
    val page = pagerState.currentPage
    val progress by animateFloatAsState(
        targetValue = OnboardingPresentation.progressFraction(page),
        animationSpec = tween(durationMillis = 300),
        label = "onboarding-progress",
    )

    LaunchedEffect(authState) {
        if (authState is AuthState.SignedIn) {
            onComplete()
        }
    }

    fun goTo(target: Int) {
        scope.launch { pagerState.animateScrollToPage(target) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 52.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = OnboardingPresentation.backVisible(page)) {
                        goTo(OnboardingPresentation.previousPage(page))
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (OnboardingPresentation.backVisible(page)) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_arrow_back),
                        contentDescription = "Back",
                        tint = colors.secondaryText,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.border),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(colors.highlight),
                )
            }
        }
        Text(
            text = context.getString(
                R.string.onboarding_step_indicator,
                OnboardingPresentation.stepNumber(page),
                OnboardingPresentation.PAGE_COUNT,
            ),
            style = AnvilTextStyles.BodySmall,
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp, end = 52.dp)
                .padding(top = 8.dp, bottom = 6.dp),
        )
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { index ->
            when (index) {
                OnboardingPresentation.PAGE_WELCOME -> WelcomePage()
                OnboardingPresentation.PAGE_FEATURES -> FeaturesPage()
                else -> AccountPage(
                    authState = authState,
                    onGoogleSignIn = onGoogleSignIn,
                    onComplete = onComplete,
                )
            }
        }
        if (OnboardingPresentation.nextButtonVisible(page)) {
            AnvilPrimaryButton(
                text = context.getString(OnboardingPresentation.nextButtonLabelRes(page)),
                onClick = { goTo(OnboardingPresentation.nextPage(page)) },
                trailingIconRes = R.drawable.anvil_ic_arrow_forward,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
            )
        }
    }
}

@Composable
private fun WelcomePage() {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val hero = buildAnnotatedString {
        append(context.getString(R.string.onboarding_p1_hero_prefix))
        withStyle(SpanStyle(color = colors.accent)) {
            append(context.getString(R.string.onboarding_p1_hero_accent))
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 16.dp),
    ) {
        Text(text = hero, style = AnvilTextStyles.Hero, color = colors.primaryText)
        Spacer(Modifier.height(10.dp))
        Text(
            text = context.getString(R.string.onboarding_p1_description),
            style = AnvilTextStyles.HeroSubtitle,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(16.dp))
        ServerPreviewCard()
        Spacer(Modifier.height(24.dp))
        UspRow(
            iconRes = R.drawable.anvil_ic_globe,
            title = context.getString(R.string.onboarding_p1_usp1_title),
            description = context.getString(R.string.onboarding_p1_usp1_desc),
        )
        Spacer(Modifier.height(14.dp))
        UspRow(
            iconRes = R.drawable.anvil_ic_lucide_gamepad,
            title = context.getString(R.string.onboarding_p1_usp2_title),
            description = context.getString(R.string.onboarding_p1_usp2_desc),
        )
        Spacer(Modifier.height(14.dp))
        UspRow(
            iconRes = R.drawable.anvil_ic_lucide_puzzle,
            title = context.getString(R.string.onboarding_p1_usp3_title),
            description = context.getString(R.string.onboarding_p1_usp3_desc),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = context.getString(R.string.onboarding_preview_note),
            style = AnvilTextStyles.BodySmall,
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ServerPreviewCard() {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    AnvilCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = context.getString(R.string.onboarding_preview_status_online),
                style = AnvilTextStyles.CardTitle.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = colors.secondaryText,
            )
            Spacer(Modifier.weight(1f))
            AnvilChip(
                text = context.getString(R.string.onboarding_preview_label),
                containerColor = colors.cardTinted,
                borderColor = colors.border,
                textColor = colors.secondaryText,
            )
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.cardElevated),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.app_icon_symbol),
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = context.getString(R.string.onboarding_preview_server_name),
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 20.sp, lineHeight = 24.sp),
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = context.getString(R.string.onboarding_preview_server_software),
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                    color = colors.secondaryText,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.cardElevated)
                .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(colors.editionJava.copy(alpha = 0.16f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = context.getString(R.string.server_ip_label_java),
                    style = AnvilTextStyles.BodySmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                    ),
                    color = colors.editionJava,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = context.getString(R.string.onboarding_preview_address),
                style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnvilChip(
                text = context.getString(R.string.onboarding_p1_usp2_short),
                containerColor = colors.cardTinted,
                borderColor = colors.border,
                textColor = colors.secondaryText,
            )
            AnvilChip(
                text = context.getString(R.string.onboarding_p1_usp3_short),
                containerColor = colors.cardTinted,
                borderColor = colors.border,
                textColor = colors.secondaryText,
            )
        }
    }
}

@Composable
private fun UspRow(iconRes: Int, title: String, description: String) {
    val colors = AnvilThemeTokens.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        AnvilIconContainer(
            iconRes = iconRes,
            containerColor = colors.cardTinted,
            tint = colors.accent,
            size = 36.dp,
            corner = 10.dp,
            iconSize = 18.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.CardTitle,
                color = colors.primaryText,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = description,
                style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = colors.secondaryText,
            )
        }
    }
}

@Composable
private fun FeaturesPage() {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 24.dp),
    ) {
        Text(
            text = context.getString(R.string.onboarding_p2_title),
            style = AnvilTextStyles.Hero,
            color = colors.primaryText,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = context.getString(R.string.onboarding_p2_description),
            style = AnvilTextStyles.HeroSubtitle,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(20.dp))
        ConsolePreviewCard()
        Spacer(Modifier.height(12.dp))
        AnvilCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnvilIconContainer(
                    iconRes = R.drawable.anvil_ic_lucide_puzzle,
                    containerColor = colors.cardTinted,
                    tint = colors.accent,
                    size = 36.dp,
                    corner = 10.dp,
                    iconSize = 18.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = context.getString(R.string.onboarding_p2_usp_title),
                        style = AnvilTextStyles.CardTitle,
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = context.getString(R.string.onboarding_p2_usp_desc),
                        style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.secondaryText,
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = context.getString(R.string.onboarding_p2_usp_meta),
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ConsolePreviewCard() {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val lines = listOf(
        OnboardingPreviewLine("00:00:00", "Starting server preview", colors.secondaryText),
        OnboardingPreviewLine("00:00:01", "Preparing level", colors.secondaryText),
        OnboardingPreviewLine("00:00:02", "Opening console", colors.secondaryText),
        OnboardingPreviewLine("00:00:03", "Ready for commands", colors.accent),
    )
    AnvilCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 12.dp, horizontal = 14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_terminal),
                contentDescription = null,
                tint = colors.primaryText,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = context.getString(R.string.preview_console),
                style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = colors.primaryText,
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = context.getString(R.string.onboarding_preview_label),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                color = colors.secondaryText,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = context.getString(R.string.preview_software),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                color = colors.secondaryText,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.cardElevated)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            lines.forEach { line ->
                Row {
                    Text(
                        text = line.time,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                        color = colors.secondaryText,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = line.message,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                        color = line.color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardElevated)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                .padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "/",
                style = AnvilTextStyles.CardTitle.copy(fontSize = 18.sp, lineHeight = 22.sp),
                color = colors.accent,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = context.getString(R.string.onboarding_preview_command),
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp),
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.anvil_ic_send),
                contentDescription = null,
                tint = colors.secondaryText.copy(alpha = 0.4f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private data class OnboardingPreviewLine(
    val time: String,
    val message: String,
    val color: androidx.compose.ui.graphics.Color,
)

@Composable
private fun AccountPage(
    authState: AuthState,
    onGoogleSignIn: () -> Unit,
    onComplete: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 32.dp),
    ) {
        Text(
            text = context.getString(R.string.onboarding_p3_title),
            style = AnvilTextStyles.Hero,
            color = colors.primaryText,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = context.getString(R.string.onboarding_p3_description),
            style = AnvilTextStyles.HeroSubtitle,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(16.dp))
        DashboardPreviewCard()
        Spacer(Modifier.height(24.dp))
        UspRow(
            iconRes = R.drawable.anvil_ic_smartphone,
            title = context.getString(R.string.onboarding_p3_benefit1_title),
            description = context.getString(R.string.onboarding_p3_benefit1_desc),
        )
        Spacer(Modifier.height(16.dp))
        UspRow(
            iconRes = R.drawable.anvil_ic_folder,
            title = context.getString(R.string.onboarding_p3_benefit2_title),
            description = context.getString(R.string.onboarding_p3_benefit2_desc),
        )
        Spacer(Modifier.height(16.dp))
        UspRow(
            iconRes = R.drawable.anvil_ic_share,
            title = context.getString(R.string.onboarding_p3_benefit3_title),
            description = context.getString(R.string.onboarding_p3_benefit3_desc),
        )
        Spacer(Modifier.height(24.dp))

        when (authState) {
            AuthState.SignedOut -> {
                AnvilGoogleButton(
                    text = context.getString(R.string.onboarding_p3_continue_google),
                    iconRes = R.drawable.anvil_ic_google,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onGoogleSignIn,
                )
                Spacer(Modifier.height(14.dp))
                OrDivider()
                Spacer(Modifier.height(14.dp))
                EmailUnavailable()
                Spacer(Modifier.height(16.dp))
                SkipForNow(onComplete = onComplete)
            }
            is AuthState.Authorizing -> {
                AnvilGoogleButton(
                    text = context.getString(R.string.onboarding_p3_continue_google),
                    iconRes = R.drawable.anvil_ic_google,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = false,
                    onClick = {},
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent,
                        trackColor = colors.border,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = context.getString(R.string.onboarding_waiting_google),
                        style = AnvilTextStyles.Body,
                        color = colors.primaryText,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = context.getString(R.string.onboarding_waiting_google_note),
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(16.dp))
                SkipForNow(onComplete = onComplete)
            }
            is AuthState.Error -> {
                Text(
                    text = authState.message,
                    style = AnvilTextStyles.Body,
                    color = colors.danger,
                )
                Spacer(Modifier.height(14.dp))
                AnvilGoogleButton(
                    text = context.getString(R.string.onboarding_try_google_again),
                    iconRes = R.drawable.anvil_ic_google,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onGoogleSignIn,
                )
                Spacer(Modifier.height(14.dp))
                OrDivider()
                Spacer(Modifier.height(14.dp))
                EmailUnavailable()
                Spacer(Modifier.height(16.dp))
                SkipForNow(onComplete = onComplete)
            }
            is AuthState.NotConfigured -> {
                AnvilCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Text(
                        text = context.getString(R.string.onboarding_signin_not_configured),
                        style = AnvilTextStyles.CardTitle,
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = context.getString(
                            R.string.onboarding_signin_missing,
                            authState.missing.joinToString(),
                        ),
                        style = AnvilTextStyles.Body,
                        color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.height(16.dp))
                SkipForNow(onComplete = onComplete)
            }
            is AuthState.SignedIn -> {
                Text(
                    text = context.getString(R.string.onboarding_signed_in_opening),
                    style = AnvilTextStyles.Body,
                    color = colors.accent,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = context.getString(R.string.onboarding_p3_not_official),
            style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EmailUnavailable() {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    AnvilSecondaryButton(
        text = context.getString(R.string.onboarding_p3_sign_up_email),
        leadingIconRes = R.drawable.anvil_ic_email,
        modifier = Modifier.fillMaxWidth(),
        enabled = false,
        onClick = {},
    )
    Spacer(Modifier.height(10.dp))
    Text(
        text = context.getString(R.string.onboarding_email_unavailable_note),
        style = AnvilTextStyles.BodySmall,
        color = colors.secondaryText,
    )
}

@Composable
private fun OrDivider() {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.border)
        Text(
            text = context.getString(R.string.onboarding_p3_or),
            style = AnvilTextStyles.BodySmall.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.96.sp,
            ),
            color = colors.secondaryText,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.border)
    }
}

@Composable
private fun SkipForNow(onComplete: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    Text(
        text = context.getString(R.string.onboarding_p3_skip),
        style = AnvilTextStyles.Body.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
        color = colors.secondaryText,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onComplete)
            .padding(12.dp),
    )
}

@Composable
private fun DashboardPreviewCard() {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    AnvilCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        containerColor = colors.background,
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .background(colors.card)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colors.border),
                )
                if (it < 2) Spacer(Modifier.width(5.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = context.getString(R.string.onboarding_preview_label),
                style = AnvilTextStyles.BodySmall.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                ),
                color = colors.secondaryText,
            )
        }
        HorizontalDivider(color = colors.border)
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(colors.card),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.app_icon_symbol),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = context.getString(R.string.onboarding_preview_dash_server_name),
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colors.highlightTint)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = context.getString(R.string.onboarding_preview_dash_online),
                                style = AnvilTextStyles.BodySmall.copy(
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = colors.accent,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = context.getString(R.string.preview_software),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 9.sp),
                            color = colors.secondaryText,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PreviewStatTile(
                    iconRes = R.drawable.anvil_ic_lucide_users,
                    label = context.getString(R.string.onboarding_preview_dash_players),
                    value = context.getString(R.string.onboarding_preview_dash_players_value),
                    detail = context.getString(R.string.onboarding_preview_dash_online_now),
                    modifier = Modifier.weight(1f),
                )
                PreviewStatTile(
                    iconRes = R.drawable.anvil_ic_bench_tps,
                    label = context.getString(R.string.onboarding_preview_dash_tps),
                    value = context.getString(R.string.onboarding_preview_dash_tps_value),
                    detail = context.getString(R.string.onboarding_preview_dash_tps_detail),
                    modifier = Modifier.weight(1f),
                )
                PreviewStatTile(
                    iconRes = R.drawable.anvil_ic_memory,
                    label = context.getString(R.string.onboarding_preview_dash_memory),
                    value = context.getString(R.string.onboarding_preview_dash_memory_value),
                    detail = context.getString(R.string.onboarding_preview_dash_memory_detail),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PreviewStatTile(
    iconRes: Int,
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.card)
            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(11.dp),
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = label,
                style = AnvilTextStyles.BodySmall.copy(fontSize = 9.sp),
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp, lineHeight = 18.sp),
            color = colors.primaryText,
            maxLines = 1,
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = detail,
            style = AnvilTextStyles.BodySmall.copy(fontSize = 9.sp, lineHeight = 12.sp),
            color = colors.secondaryText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
