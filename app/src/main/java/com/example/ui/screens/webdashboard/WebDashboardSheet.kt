package com.example.ui.screens.webdashboard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.backend.BackendRegistry
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import com.example.webdashboard.WebDashboardFeatureIcon
import com.example.webdashboard.WebDashboardPresentation
import com.example.webdashboard.WebDashboardProvider
import com.example.webdashboard.WebDashboardSnapshot

/**
 * Recovered sheet_web_dashboard.xml / item_web_dashboard_feature.xml UI.
 *
 * Renders the handle, circular monitor tile, heading/subtitle, the five recovered feature
 * rows, the plan card (trial/locked only when a provider supplies real plan state), the
 * guest link-account card, signed-in address/copy/share row and Open dashboard button.
 * The default provider is unavailable, so MineHost shows no fake dashboard address,
 * account, plan or trial; only the real feature list and an honest explanation appear.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebDashboardSheet(
    onDismissRequest: () -> Unit,
    onLinkAccount: () -> Unit,
    onOpenPremium: () -> Unit,
    provider: WebDashboardProvider = BackendRegistry.webDashboard,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snapshot by provider.snapshot.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.background,
        contentColor = colors.primaryText,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(top = 16.dp, bottom = 20.dp, start = 24.dp, end = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 16.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.warningSheetHandle),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.cardTinted),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_monitor),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = colors.accent,
                )
            }

            Text(
                text = WebDashboardPresentation.TITLE,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 12.dp),
                style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 22.sp, lineHeight = 28.sp),
                color = colors.contrast,
                textAlign = TextAlign.Center,
            )
            Text(
                text = WebDashboardPresentation.SUBTITLE,
                modifier = Modifier.padding(top = 4.dp, start = 8.dp, end = 8.dp),
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 21.sp),
                color = colors.secondaryText,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(12.dp))
            WebDashboardPresentation.features.forEach { feature ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardTinted),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(dashboardFeatureIcon(feature.icon)),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = colors.accent,
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = feature.title,
                                style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                color = colors.contrast,
                            )
                            if (feature.freeTag && WebDashboardPresentation.showFreeTag(snapshot.plan)) {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 8.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(colors.cardTinted)
                                        .padding(horizontal = 7.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        text = WebDashboardPresentation.FREE_TAG,
                                        style = AnvilTextStyles.BodySmall.copy(
                                            fontSize = 10.sp,
                                            lineHeight = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = colors.accent,
                                    )
                                }
                            }
                        }
                        Text(
                            text = feature.detail,
                            modifier = Modifier.padding(top = 2.dp),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = colors.secondaryText,
                        )
                    }
                }
            }

            if (snapshot.configured) {
                val planCard = WebDashboardPresentation.planCard(snapshot.plan)
                if (planCard != null) {
                    PlanCard(
                        title = planCard.title,
                        body = planCard.body,
                        locked = planCard.locked,
                        showPremiumLink = planCard.showPremiumLink,
                        onOpenPremium = {
                            onDismissRequest()
                            onOpenPremium()
                        },
                    )
                }
            }

            when {
                !snapshot.configured -> {
                    Text(
                        text = WebDashboardPresentation.unavailableMessage(
                            snapshot,
                            provider.unavailableReason,
                        ),
                        modifier = Modifier.padding(top = 16.dp),
                        style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = colors.secondaryText,
                    )
                }
                !snapshot.signedIn -> {
                    GuestCard()
                    PrimaryButton(
                        label = WebDashboardPresentation.LINK_ACCOUNT,
                        onClick = {
                            onDismissRequest()
                            onLinkAccount()
                        },
                    )
                }
                WebDashboardPresentation.hasDashboardLink(snapshot) -> {
                    SignedInContent(
                        snapshot = snapshot,
                        onCopy = {
                            val address = snapshot.dashboardAddress.orEmpty()
                            clipboard.setText(AnnotatedString(address))
                            Toast.makeText(
                                context,
                                WebDashboardPresentation.ADDRESS_COPIED,
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        onShare = {
                            shareDashboardUrl(context, snapshot.dashboardUrl.orEmpty())
                        },
                        onOpen = {
                            openDashboardUrl(context, snapshot.dashboardUrl.orEmpty())
                        },
                    )
                }
                else -> {
                    Text(
                        text = WebDashboardPresentation.unavailableMessage(
                            snapshot,
                            provider.unavailableReason,
                        ),
                        modifier = Modifier.padding(top = 16.dp),
                        style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = colors.secondaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanCard(
    title: String,
    body: String,
    locked: Boolean,
    showPremiumLink: Boolean,
    onOpenPremium: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardTinted),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 16.dp, height = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(
                        if (locked) R.drawable.anvil_ic_lock else R.drawable.anvil_ic_clock,
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = colors.secondaryText,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        modifier = Modifier.weight(1f),
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 19.sp),
                        color = colors.contrast,
                    )
                    if (showPremiumLink) {
                        Text(
                            text = WebDashboardPresentation.SEE_PREMIUM,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenPremium)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            style = AnvilTextStyles.BodySmall.copy(
                                fontSize = 13.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = colors.accent,
                        )
                    }
                }
                Text(
                    text = body,
                    modifier = Modifier.padding(top = 2.dp),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = colors.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun GuestCard() {
    val colors = AnvilThemeTokens.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardTinted),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Box(
                modifier = Modifier.size(width = 16.dp, height = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_link),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = colors.warn,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            ) {
                Text(
                    text = WebDashboardPresentation.GUEST_TITLE,
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 19.sp),
                    color = colors.contrast,
                )
                Text(
                    text = WebDashboardPresentation.GUEST_BODY,
                    modifier = Modifier.padding(top = 2.dp),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = colors.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun SignedInContent(
    snapshot: WebDashboardSnapshot,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val address = snapshot.dashboardAddress.orEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .height(52.dp)
            .clip(RoundedCornerShape(38.dp))
            .background(colors.button)
            .border(1.dp, colors.border, RoundedCornerShape(38.dp))
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.anvil_ic_globe),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.secondaryText,
        )
        SelectionContainer(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp),
        ) {
            Text(
                text = address,
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                color = colors.contrast,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onCopy,
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_copy),
                contentDescription = WebDashboardPresentation.COPY_ADDRESS,
                modifier = Modifier.size(20.dp),
                tint = colors.secondaryText,
            )
        }
        IconButton(
            onClick = onShare,
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_share_nodes),
                contentDescription = WebDashboardPresentation.SEND_LINK,
                modifier = Modifier.size(20.dp),
                tint = colors.secondaryText,
            )
        }
    }

    val accountLabel = snapshot.accountLabel?.takeIf { it.isNotBlank() }
    if (accountLabel != null) {
        val isGoogle = snapshot.accountProvider.equals("google", ignoreCase = true)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(
                    if (isGoogle) R.drawable.anvil_ic_google else R.drawable.anvil_ic_email,
                ),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (isGoogle) Color.Unspecified else colors.secondaryText,
            )
            Text(
                text = WebDashboardPresentation.signInLabel(
                    snapshot.accountProvider,
                    accountLabel,
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    Spacer(Modifier.height(16.dp))
    PrimaryButton(
        label = WebDashboardPresentation.OPEN_DASHBOARD,
        onClick = onOpen,
    )
}

@Composable
private fun PrimaryButton(
    label: String,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = colors.background,
        ),
        contentPadding = PaddingValues(0.dp),
    ) {
        Text(
            text = label,
            style = AnvilTextStyles.Button.copy(fontSize = 16.sp, lineHeight = 20.sp),
            color = colors.background,
        )
    }
}

private fun dashboardFeatureIcon(icon: WebDashboardFeatureIcon): Int = when (icon) {
    WebDashboardFeatureIcon.CONSOLE -> R.drawable.anvil_ic_lucide_terminal
    WebDashboardFeatureIcon.PLAYERS -> R.drawable.anvil_ic_lucide_users
    WebDashboardFeatureIcon.STATS -> R.drawable.anvil_ic_lucide_activity
    WebDashboardFeatureIcon.FILES -> R.drawable.anvil_ic_lucide_folder_up
    WebDashboardFeatureIcon.SHARE -> R.drawable.anvil_ic_lucide_user_plus
}

private fun openDashboardUrl(context: Context, url: String) {
    if (url.isBlank()) return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        Toast.makeText(
            context,
            WebDashboardPresentation.OPEN_FAILED,
            Toast.LENGTH_SHORT,
        ).show()
    }
}

private fun shareDashboardUrl(context: Context, url: String) {
    if (url.isBlank()) return
    try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, WebDashboardPresentation.shareText(url))
        }
        context.startActivity(
            Intent.createChooser(intent, WebDashboardPresentation.SEND_LINK),
        )
    } catch (e: Exception) {
        Toast.makeText(
            context,
            WebDashboardPresentation.SHARE_FAILED,
            Toast.LENGTH_SHORT,
        ).show()
    }
}
