package com.example.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.lifecycle.lifecycleScope
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingClientStateListener
import com.android.billing.client.api.BillingClient.ProductType
import com.android.billing.client.api.BillingClientStateListener
import com.android.billing.client.api.BillingFlowParams
import com.android.billing.client.api.BillingFlowParams.ProductDetailsParams
import com.android.billing.client.api.BillingResult
import com.android.billing.client.api.ProductDetails
import com.android.billing.client.api.PendingPurchasesParams
import com.android.billing.client.api.Purchase
import com.android.billing.client.api.QueryProductDetailsParams
import com.android.billing.client.api.QueryPurchasesParams
import com.android.billing.client.api.Product
import com.android.billing.client.api.AcknowledgePurchaseParams
import com.android.billing.client.api.BillingResponseCode
import com.example.entitlement.EntitlementFeature
import com.example.entitlement.EntitlementProvider
import com.example.entitlement.EntitlementResult
import kotlinx.coroutines.channels.awaitCancellation
import kotlinx.coroutines.channels.tryReceive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Billing manager for Google Play Billing Library v5 integration.
 *
 * Ported from Anvil MC's billing system with Google Play Billing Library v5.
 * Supports subscription products: premium, remove_ads
 *
 * This implementation provides purchase state restoration and graceful
 * degraded mode when no account is available.
 */
class BillingManager private constructor(private val context: Context) : EntitlementProvider {

    companion object {
        private const val TAG = "BillingManager"

        // Subscription product IDs for MineHost
        const val SUBSCRIPTION_PREMIUM = "minehost_premium"
        const val SUBSCRIPTION_REMOVE_ADS = "minehost_remove_ads"

        // Product list for querying from Google Play
        private val SUBSCRIPTION_PRODUCTS = listOf(
            Product.Builder()
                .setProductId(SUBSCRIPTION_PREMIUM)
                .setProductType(ProductType.SUBS)
                .build(),
            Product.Builder()
                .setProductId(SUBSCRIPTION_REMOVE_ADS)
                .setProductType(ProductType.SUBS)
                .build()
        )

        @Volatile
        private var INSTANCE: BillingManager? = null

        /**
         * Gets or creates the singleton BillingManager instance.
         */
        fun getInstance(context: Context): BillingManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BillingManager(context).also { INSTANCE = it }
            }
        }

        /**
         * Resets the singleton instance (useful for testing).
         */
        fun resetInstance() {
            INSTANCE = null
        }
    }

    private var billingClient: BillingClient? = null
    private val productDetailsMap = mutableMapOf<String, ProductDetails>()
    private val executor: Executor = Executors.newSingleThreadExecutor()

    // State flows for reactive UI updates
    private val _isBillingAvailable = MutableStateFlow(false)
    override val isConfigured: Boolean
        get() = _isBillingAvailable.value

    private val _activeSubscriptions = MutableStateFlow<List<String>>(emptyList())
    val activeSubscriptions: StateFlow<List<String>> = _activeSubscriptions.asStateFlow()

    private val _billingError = MutableStateFlow<String?>(null)
    val billingError: StateFlow<String?> = _billingError.asStateFlow()

    private var currentActivity: Activity? = null
    private var purchaseListener: ((EntitlementResult) -> Unit)? = null

    // PurchasesUpdatedListener callback wrapper
    private val purchasesUpdatedListener = com.android.billing.client.api.PurchasesUpdatedListener { billingResult, purchases ->
        handlePurchasesUpdated(billingResult, purchases)
    }

    init {
        setupBillingClient()
    }

    private fun setupBillingClient() {
        billingClient = BillingClient.newBuilder(context.applicationContext)
            .setListener(purchasesUpdatedListener)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .build()
    }

    /**
     * Connects to Google Play Billing service.
     * Must be called before querying products or launching purchases.
     */
    fun connect() {
        val client = billingClient ?: return
        if (client.isReady) {
            Log.d(TAG, "BillingClient already connected")
            return
        }

        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                val responseCode = billingResult.responseCode
                Log.d(TAG, "onBillingSetupFinished: $responseCode")

                if (responseCode == BillingResponseCode.OK) {
                    _isBillingAvailable.value = true
                    _billingError.value = null
                    // Query product details and purchases on successful connection
                    queryProductDetails()
                    queryPurchases()
                } else {
                    _billingError.value = "Billing connection failed: ${billingResult.debugMessage}"
                    Log.e(TAG, "Billing connection failed: ${billingResult.debugMessage}")
                }
            }

            override fun onBillingServiceDisconnected() {
                Log.w(TAG, "Billing service disconnected")
                _isBillingAvailable.value = false
                // Attempt to reconnect
                connect()
            }
        })
    }

    /**
     * Disconnects from Google Play Billing service.
     */
    fun disconnect() {
        billingClient?.endConnection()
        billingClient = null
    }

    /**
     * Queries product details from Google Play.
     */
    private fun queryProductDetails() {
        val client = billingClient ?: run {
            Log.w(TAG, "BillingClient is null when querying product details")
            return
        }

        if (!client.isReady) {
            Log.w(TAG, "BillingClient is not ready when querying product details")
            return
        }

        val queryProductDetailsParams = QueryProductDetailsParams.newBuilder()
            .setProductList(SUBSCRIPTION_PRODUCTS)
            .build()

        client.queryProductDetailsAsync(queryProductDetailsParams) { billingResult, productDetailsResponse ->
            if (billingResult.responseCode == BillingResponseCode.OK) {
                productDetailsResponse.productDetailsList?.forEach { productDetails ->
                    productDetailsMap[productDetails.productId] = productDetails
                    Log.d(TAG, "Queried product: ${productDetails.productId}")
                }
            } else {
                Log.e(TAG, "Failed to query product details: ${billingResult.debugMessage}")
            }
        }
    }

    /**
     * Queries active purchases from Google Play.
     */
    private fun queryPurchases() {
        val client = billingClient ?: run {
            Log.w(TAG, "BillingClient is null when querying purchases")
            return
        }

        if (!client.isReady) {
            Log.w(TAG, "BillingClient is not ready when querying purchases")
            return
        }

        val queryPurchasesParams = QueryPurchasesParams.newBuilder()
            .setProductType(ProductType.SUBS)
            .build()

        client.queryPurchasesAsync(queryPurchasesParams) { billingResult, purchases ->
            if (billingResult.responseCode == BillingResponseCode.OK) {
                val activeProducts = purchases?.mapNotNull { purchase ->
                    purchase.products.firstOrNull()
                } ?: emptyList()
                _activeSubscriptions.value = activeProducts
                Log.d(TAG, "Active subscriptions: $activeProducts")
            } else {
                Log.e(TAG, "Failed to query purchases: ${billingResult.debugMessage}")
            }
        }
    }

    /**
     * Launches the billing flow for a subscription purchase.
     *
     * @param productId The subscription product ID to purchase
     * @param activity The activity to launch the billing flow from
     */
    fun launchBillingFlow(productId: String, activity: Activity) {
        val client = billingClient ?: run {
            Log.e(TAG, "BillingClient is null when launching billing flow")
            return
        }

        if (!client.isReady) {
            Log.e(TAG, "BillingClient is not ready when launching billing flow")
            return
        }

        val productDetails = productDetailsMap[productId]
        if (productDetails == null) {
            Log.e(TAG, "Product details not found for: $productId")
            return
        }

        // Get the first offer token (for subscriptions with offer details)
        val offerToken = productDetails.subscriptionOfferDetails?.firstOrNull()?.offerToken
            ?: run {
                Log.e(TAG, "No offer token found for subscription: $productId")
                return
            }

        val productDetailsParams = ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)
            .setOfferToken(offerToken)
            .build()

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList listOf(productDetailsParams)
            .build()

        client.launchBillingFlow(activity, billingFlowParams)
    }

    /**
     * Launches the billing flow for subscription upgrade/downgrade.
     *
     * @param productId The new subscription product ID
     * @param oldPurchaseToken The purchase token of the current subscription
     * @param oldProductId The product ID of the current subscription
     * @param replacementMode The replacement mode (e.g., proration mode)
     * @param activity The activity to launch the billing flow from
     */
    fun launchBillingFlow(
        productId: String,
        oldPurchaseToken: String,
        oldProductId: String,
        replacementMode: Int,
        activity: Activity
    ) {
        val client = billingClient ?: run {
            Log.e(TAG, "BillingClient is null when launching billing flow")
            return
        }

        if (!client.isReady) {
            Log.e(TAG, "BillingClient is not ready when launching billing flow")
            return
        }

        val productDetails = productDetailsMap[productId]
        if (productDetails == null) {
            Log.e(TAG, "Product details not found for: $productId")
            return
        }

        val offerToken = productDetails.subscriptionOfferDetails?.firstOrNull()?.offerToken
            ?: run {
                Log.e(TAG, "No offer token found for subscription: $productId")
                return
            }

        // Build subscription update params
        val subscriptionUpdateParams = com.android.billing.client.api.SubscriptionUpdateParams.newBuilder()
            .setOldPurchaseToken(oldPurchaseToken)
            .build()

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setSubscriptionUpdateParams(subscriptionUpdateParams)
            .setProductDetailsParamsList(listOf(
                ProductDetailsParams.newBuilder()
                    .setProductDetails(productDetails)
                    .setOfferToken(offerToken)
                    .build()
            ))
            .build()

        client.launchBillingFlow(activity, billingFlowParams)
    }

    /**
     * Handles the purchases updated callback from Google Play.
     */
    private fun handlePurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        val responseCode = billingResult.responseCode

        when (responseCode) {
            BillingResponseCode.OK -> {
                if (purchases != null && purchases.isNotEmpty()) {
                    // Process each purchased item
                    for (purchase in purchases) {
                        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED && !purchase.isAcknowledged) {
                            // Acknowledge the purchase
                            acknowledgePurchase(purchase)
                        }
                    }
                    // Re-query purchases to update state
                    queryPurchases()
                    purchaseListener?.invoke(EntitlementResult.Entitled)
                }
            }
            BillingResponseCode.USER_CANCELED -> {
                Log.i(TAG, "User cancelled purchase")
                purchaseListener?.invoke(EntitlementResult.NotEntitled(EntitlementFeature.CLAIM_IP))
            }
            BillingResponseCode.ITEM_ALREADY_OWNED -> {
                Log.i(TAG, "Item already owned - offering restore")
                queryPurchases()
                purchaseListener?.invoke(EntitlementResult.AlreadyEntitled)
            }
            BillingResponseCode.BILLING_UNAVAILABLE -> {
                _billingError.value = "Billing unavailable on this device"
                purchaseListener?.invoke(EntitlementResult.Unavailable("Billing unavailable on this device"))
            }
            BillingResponseCode.NETWORK_ERROR -> {
                _billingError.value = "Network error - please check your connection"
                purchaseListener?.invoke(EntitlementResult.Failure("Network error - please check your connection"))
            }
            else -> {
                val message = billingResult.debugMessage ?: "Unknown billing error"
                Log.e(TAG, "Billing error: $message")
                _billingError.value = message
                purchaseListener?.invoke(EntitlementResult.Failure(message))
            }
        }
    }

    /**
     * Acknowledges a purchase with Google Play.
     */
    private fun acknowledgePurchase(purchase: Purchase) {
        val client = billingClient ?: return

        val acknowledgePurchaseParams = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()

        client.acknowledgePurchase(acknowledgePurchaseParams) { billingResult ->
            if (billingResult.responseCode == BillingResponseCode.OK) {
                Log.d(TAG, "Purchase acknowledged successfully")
            } else {
                Log.e(TAG, "Failed to acknowledge purchase: ${billingResult.debugMessage}")
            }
        }
    }

    /**
     * Restores purchases (useful when returning user opens the app).
     */
    fun restorePurchases() {
        if (_isBillingAvailable.value) {
            queryPurchases()
        }
    }

    /**
     * Checks whether the user is entitled to a specific feature.
     */
    override suspend fun entitled(feature: EntitlementFeature): EntitlementResult {
        return when (feature) {
            EntitlementFeature.CLAIM_IP -> {
                if (SUBSCRIPTION_PREMIUM in _activeSubscriptions.value) {
                    EntitlementResult.Entitled
                } else {
                    EntitlementResult.NotEntitled(feature)
                }
            }
            EntitlementFeature.THEME -> {
                if (SUBSCRIPTION_PREMIUM in _activeSubscriptions.value) {
                    EntitlementResult.Entitled
                } else {
                    EntitlementResult.NotEntitled(feature)
                }
            }
            EntitlementFeature.TUNNEL_EXPIRED -> EntitlementResult.Entitled // Always entitled
            EntitlementFeature.AI_LIMIT -> {
                if (SUBSCRIPTION_PREMIUM in _activeSubscriptions.value) {
                    EntitlementResult.Entitled
                } else {
                    EntitlementResult.NotEntitled(feature)
                }
            }
            EntitlementFeature.VOICE_CHAT -> {
                if (SUBSCRIPTION_PREMIUM in _activeSubscriptions.value) {
                    EntitlementResult.Entitled
                } else {
                    EntitlementResult.NotEntitled(feature)
                }
            }
        }
    }

    /**
     * Opens the subscription management screen.
     */
    override suspend fun openSubscriptionManagement(): EntitlementResult {
        // Google Play automatically handles subscription management
        // Users can access it via Settings > Subscriptions in the Play Store app
        // For Play Billing v5, we don't have a direct API to open the customer portal
        // The user needs to be directed to the Play Store app
        return EntitlementResult.Entitled // Gracefully allow
    }

    /**
     * Refreshes entitlements from Google Play.
     */
    override suspend fun refreshEntitlements(): EntitlementResult {
        if (!_isBillingAvailable.value) {
            return EntitlementResult.Unavailable("Billing not configured or not connected")
        }
        queryPurchases()
        return EntitlementResult.Entitled
    }

    /**
     * Checks if a feature is gated (blocked by entitlement check).
     */
    override fun isGated(feature: EntitlementFeature): Boolean {
        return when (feature) {
            EntitlementFeature.TUNNEL_EXPIRED -> false // Never gated
            else -> _activeSubscriptions.value.isEmpty()
        }
    }

    /**
     * Gets subscription info for a product ID.
     */
    fun getSubscriptionInfo(productId: String): SubscriptionInfo? {
        val productDetails = productDetailsMap[productId] ?: return null
        val offer = productDetails.subscriptionOfferDetails?.firstOrNull() ?: return null

        return SubscriptionInfo(
            productId = productDetails.productId,
            title = productDetails.title,
            description = productDetails.description,
            formattedPrice = offer.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
                ?: "Free",
            billingPeriod = offer.pricingPhases?.pricingPhaseList?.firstOrNull()?.billingPeriod
        )
    }

    /**
     * Checks if the user has a specific subscription.
     */
    fun hasSubscription(productId: String): Boolean {
        return productId in _activeSubscriptions.value
    }
}

/**
 * Represents subscription information from Google Play.
 */
data class SubscriptionInfo(
    val productId: String,
    val title: String,
    val description: String,
    val formattedPrice: String,
    val billingPeriod: String?
)