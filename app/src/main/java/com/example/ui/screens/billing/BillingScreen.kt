package com.example.ui.screens.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.example.billing.BillingManager
import com.example.ui.components.GlassCard
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.components.MineHostButton
import com.example.ui.components.MineHostPageTitle
import com.example.ui.theme.MineHostBackgroundBottom
import com.example.ui.theme.MineHostBackgroundTop
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.MineHostTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingScreen(
    billingManager: BillingManager,
    onBack: () -> Unit
) {
    var pendingProductId by remember { mutableStateOf<String?>(null) }
    val billingResult = remember { mutableStateOf<String?>(null) }

    val isConfigured = billingManager.isConfigured
    val activeSubscriptions by billingManager.activeSubscriptions.collectAsState()
    val billingError by billingManager.billingError.collectAsState()

    // Query subscriptions on every recomposition with available billing
    LaunchedEffect(isConfigured) {
        if (isConfigured) {
            // Query is done automatically on connection, but we can trigger refresh here if needed
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MineHostBackgroundTop, MineHostBackgroundBottom)))
            .padding(horizontal = 16.dp)
    ) {
        MineHostBrandHeader(
            showBack = true,
            onBack = onBack,
            compact = true
        )

        MineHostPageTitle(
            title = "Subscriptions",
            subtitle = "Manage your MineHost premium features and remove ads",
            modifier = Modifier.padding(top = 4.dp)
        )

        Spacer(Modifier.height(8.dp))

        // Billing status
        if (!isConfigured) {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        "Google Play Billing not available",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Billing requires the Google Play Store app on this device.",
                        color = MineHostTextSecondary
                    )
                }
            }
        }

        // Active subscriptions
        if (activeSubscriptions.isNotEmpty()) {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Subscriptions,
                            contentDescription = null,
                            tint = MineHostBlue,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Active Subscriptions",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    activeSubscriptions.forEach { productId ->
                        SubscriptionCard(
                            productId = productId,
                            billingManager = billingManager
                        )
                    }
                }
            }
        }

        // Available subscriptions
        val availableSubscriptions = listOf(
            BillingManager.SUBSCRIPTION_PREMIUM to "Premium",
            BillingManager.SUBSCRIPTION_REMOVE_ADS to "Remove Ads"
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(availableSubscriptions) { (productId, productName) ->
                SubscriptionItemCard(
                    productId = productId,
                    productName = productName,
                    isOwned = productId in activeSubscriptions,
                    onPurchase = { pendingProductId = productId }
                )
            }
        }

        // Error message
        billingError?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // Result message
        billingResult.value?.let { result ->
            Text(
                text = result,
                color = MineHostBlue,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }
    }
}

@Composable
private fun SubscriptionCard(
    productId: String,
    billingManager: BillingManager
) {
    val info = billingManager.getSubscriptionInfo(productId)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MineHostBlue.copy(alpha = 0.1f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = when (productId) {
                    BillingManager.SUBSCRIPTION_PREMIUM -> "Premium"
                    BillingManager.SUBSCRIPTION_REMOVE_ADS -> "Remove Ads"
                    else -> productId
                },
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = info?.formattedPrice ?: "Active",
                style = MaterialTheme.typography.bodyMedium,
                color = MineHostBlue
            )
        }
    }
}

@Composable
private fun SubscriptionItemCard(
    productId: String,
    productName: String,
    isOwned: Boolean,
    onPurchase: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        productName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1
                    )
                    val description = when (productName) {
                        "Premium" -> "Unlock unlimited features"
                        "Remove Ads" -> "Remove all advertisements"
                        else -> "Unlock premium features"
                    }
                    Text(
                        description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary
                    )
                }
                if (isOwned) {
                    Surface(
                        color = MineHostBlue.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            "Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MineHostBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            MineHostButton(
                text = if (isOwned) "Manage Subscription" else "Subscribe",
                onClick = { onPurchase() },
                enabled = !isOwned,
                modifier = Modifier.align(Alignment.End),
                containerColor = if (isOwned) MineHostBlue.copy(alpha = 0.5f) else MineHostBlue
            )
        }
    }
}

/**
 * Helper composable to show a refresh button
 */
@Composable
private fun RefreshButton(
    onRefresh: () -> Unit,
    enabled: Boolean
) {
    IconButton(
        onClick = onRefresh,
        enabled = enabled
    ) {
        Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = "Refresh subscriptions"
        )
    }
}