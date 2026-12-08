package com.example.sidequest.data.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.example.sidequest.core.AppPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One purchasable base plan (or its best eligible offer) of the premium subscription. */
data class SubscriptionPlan(
    val basePlanId: String,
    val offerToken: String,
    /** Recurring price as formatted by Google Play, e.g. "4,99 zł". */
    val formattedPrice: String,
    /** ISO-8601 billing period of the recurring price, e.g. P1M or P1Y. */
    val billingPeriod: String,
    /** ISO-8601 length of a free trial, when this offer starts with one. */
    val freeTrialPeriod: String?,
)

sealed interface StoreState {
    data object Connecting : StoreState
    /** Google Play Billing is missing, disconnected, or the product is not published yet. */
    data object Unavailable : StoreState
    data class Ready(val plans: List<SubscriptionPlan>) : StoreState
}

enum class PurchaseState { IDLE, LAUNCHING, PENDING, CANCELLED, FAILED, ALREADY_OWNED }

/**
 * Google Play Billing for the single premium subscription.
 *
 * Entitlement is decided on the device from Play's purchase records. There is no backend, so purchase
 * tokens are not verified server-side; the last known state is cached so premium works offline.
 */
class BillingRepository(context: Context, private val preferences: AppPreferences) {
    private val mutablePremium = MutableStateFlow(preferences.cachedPremium)
    val premium: StateFlow<Boolean> = mutablePremium.asStateFlow()

    private val mutableStoreState = MutableStateFlow<StoreState>(StoreState.Connecting)
    val storeState: StateFlow<StoreState> = mutableStoreState.asStateFlow()

    private val mutablePurchaseState = MutableStateFlow(PurchaseState.IDLE)
    val purchaseState: StateFlow<PurchaseState> = mutablePurchaseState.asStateFlow()

    private var productDetails: ProductDetails? = null

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases -> onPurchasesUpdated(result, purchases) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun connect() {
        if (client.isReady) {
            refresh()
            return
        }
        mutableStoreState.value = StoreState.Connecting
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    refresh()
                } else {
                    Log.w(TAG, "Billing setup failed: ${result.responseCode}")
                    mutableStoreState.value = StoreState.Unavailable
                }
            }

            override fun onBillingServiceDisconnected() {
                // Auto reconnection is enabled; the next call reconnects.
            }
        })
    }

    /** Reloads products and purchases; call when the app returns to the foreground. */
    fun refresh() {
        if (!client.isReady) {
            connect()
            return
        }
        queryProducts()
        queryPurchases()
    }

    private fun queryProducts() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PREMIUM_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build(),
                ),
            )
            .build()
        client.queryProductDetailsAsync(params) { result, details ->
            val product = details.productDetailsList.firstOrNull { it.productId == PREMIUM_PRODUCT_ID }
            if (result.responseCode != BillingClient.BillingResponseCode.OK || product == null) {
                Log.w(TAG, "Premium product unavailable: ${result.responseCode}")
                mutableStoreState.value = StoreState.Unavailable
                return@queryProductDetailsAsync
            }
            productDetails = product
            val plans = product.subscriptionOfferDetails.orEmpty().toPlans()
            mutableStoreState.value = if (plans.isEmpty()) StoreState.Unavailable else StoreState.Ready(plans)
        }
    }

    private fun queryPurchases() {
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                applyPurchases(purchases)
            } else {
                Log.w(TAG, "Purchase query failed: ${result.responseCode}")
            }
        }
    }

    fun launchPurchase(activity: Activity, plan: SubscriptionPlan) {
        val details = productDetails ?: run {
            mutablePurchaseState.value = PurchaseState.FAILED
            return
        }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .setOfferToken(plan.offerToken)
                        .build(),
                ),
            )
            .build()
        mutablePurchaseState.value = PurchaseState.LAUNCHING
        val result = client.launchBillingFlow(activity, params)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            mutablePurchaseState.value = result.responseCode.toPurchaseState()
        }
    }

    fun clearPurchaseState() {
        mutablePurchaseState.value = PurchaseState.IDLE
    }

    private fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val list = purchases.orEmpty()
                mutablePurchaseState.value = if (list.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
                    PurchaseState.PENDING
                } else {
                    PurchaseState.IDLE
                }
                // An update only reports the changed purchase; requery so the entitlement reflects all of them.
                list.filter(::grantsPremium).forEach(::acknowledgeIfNeeded)
                if (list.any(::grantsPremium)) setPremium(true)
                queryPurchases()
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                mutablePurchaseState.value = PurchaseState.ALREADY_OWNED
                queryPurchases()
            }
            else -> mutablePurchaseState.value = result.responseCode.toPurchaseState()
        }
    }

    private fun applyPurchases(purchases: List<Purchase>) {
        val active = purchases.filter(::grantsPremium)
        active.forEach(::acknowledgeIfNeeded)
        setPremium(active.isNotEmpty())
        if (purchases.any { it.purchaseState == Purchase.PurchaseState.PENDING && PREMIUM_PRODUCT_ID in it.products }) {
            mutablePurchaseState.value = PurchaseState.PENDING
        } else if (mutablePurchaseState.value == PurchaseState.PENDING) {
            mutablePurchaseState.value = PurchaseState.IDLE
        }
    }

    private fun grantsPremium(purchase: Purchase): Boolean =
        PREMIUM_PRODUCT_ID in purchase.products &&
            purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
            !purchase.isSuspended

    private fun acknowledgeIfNeeded(purchase: Purchase) {
        if (purchase.isAcknowledged) return
        // Play refunds subscriptions that stay unacknowledged for three days; a failure retries on the next refresh.
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
        client.acknowledgePurchase(params) { result ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.w(TAG, "Acknowledgement failed: ${result.responseCode}")
            }
        }
    }

    private fun setPremium(value: Boolean) {
        preferences.cachedPremium = value
        mutablePremium.value = value
    }

    companion object {
        const val PREMIUM_PRODUCT_ID = "sidequest_premium"
        const val MONTHLY_BASE_PLAN = "monthly"
        const val YEARLY_BASE_PLAN = "yearly"
        private const val TAG = "SideQuestBilling"
    }
}

private fun Int.toPurchaseState(): PurchaseState = when (this) {
    BillingClient.BillingResponseCode.USER_CANCELED -> PurchaseState.CANCELLED
    BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> PurchaseState.ALREADY_OWNED
    else -> PurchaseState.FAILED
}

/** Picks one offer per base plan, preferring an eligible free trial, and orders monthly before yearly. */
internal fun List<ProductDetails.SubscriptionOfferDetails>.toPlans(): List<SubscriptionPlan> =
    groupBy { it.basePlanId }
        .mapNotNull { (basePlanId, offers) ->
            val chosen = offers.firstOrNull { offer ->
                offer.pricingPhases.pricingPhaseList.firstOrNull()?.priceAmountMicros == 0L
            } ?: offers.firstOrNull { it.offerId == null } ?: offers.firstOrNull() ?: return@mapNotNull null
            val phases = chosen.pricingPhases.pricingPhaseList
            val recurring = phases.lastOrNull() ?: return@mapNotNull null
            val trial = phases.firstOrNull()?.takeIf { it.priceAmountMicros == 0L && phases.size > 1 }
            SubscriptionPlan(
                basePlanId = basePlanId,
                offerToken = chosen.offerToken,
                formattedPrice = recurring.formattedPrice,
                billingPeriod = recurring.billingPeriod,
                freeTrialPeriod = trial?.billingPeriod,
            )
        }
        .sortedBy {
            when (it.basePlanId) {
                BillingRepository.MONTHLY_BASE_PLAN -> 0
                BillingRepository.YEARLY_BASE_PLAN -> 1
                else -> 2
            }
        }
