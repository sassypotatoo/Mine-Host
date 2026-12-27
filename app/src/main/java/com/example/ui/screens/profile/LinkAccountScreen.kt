package com.example.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainViewModel
import com.example.R
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Recreated Anvil link-account screen (fragment_link_account.xml). Google launches the
 * existing Supabase OAuth flow; email opens the recovered sign-up form in linking mode,
 * whose pending backend returns an honest error until production wiring exists.
 */
@Composable
fun LinkAccountScreen(
    viewModel: MainViewModel,
    onContinueWithEmail: () -> Unit,
    onSkip: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current

    fun launchGoogle() {
        viewModel.createGoogleLoginIntent().fold(
            onSuccess = { context.startActivity(it) },
            onFailure = { viewModel.showMessage(it.message ?: "Unable to start Google sign-in") },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Spacer(Modifier.height(48.dp))
        Icon(
            painter = painterResource(R.drawable.anvil_ic_key),
            contentDescription = null,
            tint = colors.highlight,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.link_account_headline_subscription),
            style = AnvilTextStyles.Hero.copy(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
            color = colors.primaryText,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.link_account_subtext_subscription),
            style = AnvilTextStyles.Body.copy(fontSize = 16.sp, lineHeight = 22.sp),
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(40.dp))

        Button(
            onClick = { launchGoogle() },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.contrast,
                contentColor = colors.background,
            ),
            border = BorderStroke(1.dp, colors.border),
            contentPadding = PaddingValues(horizontal = 20.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_google),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.onboarding_p3_continue_google),
                style = AnvilTextStyles.Button.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.45.sp),
            )
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onContinueWithEmail,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.card,
                contentColor = colors.contrast,
            ),
            border = BorderStroke(1.dp, colors.border),
            contentPadding = PaddingValues(horizontal = 20.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_email),
                contentDescription = null,
                tint = colors.contrast,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.link_account_continue_email),
                style = AnvilTextStyles.Button.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.45.sp),
            )
        }

        Spacer(Modifier.height(20.dp))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.link_account_skip),
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                color = colors.secondaryText,
                modifier = Modifier
                    .clickable(onClick = onSkip)
                    .padding(8.dp),
            )
        }
    }
}
