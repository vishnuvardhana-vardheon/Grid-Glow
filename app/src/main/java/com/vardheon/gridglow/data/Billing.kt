package com.vardheon.gridglow.data

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.consumePurchase
import com.vardheon.gridglow.online.Analytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** One in-app product. IDs must match products created in Play Console. */
data class StoreItem(val id: String, val title: String, val coins: Int, val bombs: Int = 0, val consumable: Boolean = true, val removesAds: Boolean = false)

object Catalog {
    val items = listOf(
        StoreItem("coins_small", "Pouch of Coins", 500),
        StoreItem("coins_medium", "Chest of Coins", 1500, bombs = 2),
        StoreItem("coins_large", "Vault of Coins", 5000, bombs = 6),
        StoreItem("starter_bundle", "Starter Bundle", 1200, bombs = 3, consumable = false),
        StoreItem("remove_ads", "Remove Ads", 0, consumable = false, removesAds = true),
    )
    fun byId(id: String) = items.firstOrNull { it.id == id }
}

/**
 * Google Play Billing: coin packs (consumable), starter bundle and remove-ads
 * (one-time). Prices are set in Play Console and shown localised here.
 */
class Billing(context: Context, private val prefs: Prefs, private val onGranted: (StoreItem) -> Unit) : PurchasesUpdatedListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val client = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private val _prices = MutableStateFlow<Map<String, String>>(emptyMap())
    val prices: StateFlow<Map<String, String>> = _prices
    private val details = HashMap<String, ProductDetails>()
    val ready get() = client.isReady

    fun connect() {
        if (client.isReady) return
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) {
                if (r.responseCode == BillingClient.BillingResponseCode.OK) { queryProducts(); restore() }
            }
            override fun onBillingServiceDisconnected() {}
        })
    }

    private fun queryProducts() {
        val params = QueryProductDetailsParams.newBuilder().setProductList(Catalog.items.map {
            QueryProductDetailsParams.Product.newBuilder().setProductId(it.id).setProductType(BillingClient.ProductType.INAPP).build()
        }).build()
        client.queryProductDetailsAsync(params) { r, result ->
            val list = result.productDetailsList
            if (r.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            list.forEach { details[it.productId] = it }
            _prices.value = list.associate { it.productId to (it.oneTimePurchaseOfferDetails?.formattedPrice ?: "") }
        }
    }

    /** Re-applies owned one-time products (reinstall, new device) and finishes pending ones. */
    fun restore() {
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { r, purchases ->
            if (r.responseCode == BillingClient.BillingResponseCode.OK) purchases.forEach { handle(it, restoring = true) }
        }
    }

    fun buy(activity: Activity, id: String): Boolean {
        val d = details[id] ?: return false
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()))
            .build()
        return client.launchBillingFlow(activity, params).responseCode == BillingClient.BillingResponseCode.OK
    }

    override fun onPurchasesUpdated(r: BillingResult, purchases: MutableList<Purchase>?) {
        if (r.responseCode == BillingClient.BillingResponseCode.OK) purchases?.forEach { handle(it, restoring = false) }
        else Log.i("GridGlow", "Purchase result ${r.responseCode}")
    }

    private fun handle(p: Purchase, restoring: Boolean) {
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED) return
        val items = p.products.mapNotNull { Catalog.byId(it) }
        scope.launch {
            for (item in items) {
                if (item.consumable) {
                    // Grant once, then consume so it can be bought again.
                    val res = client.consumePurchase(ConsumeParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
                    if (res.billingResult.responseCode == BillingClient.BillingResponseCode.OK) grant(item)
                } else {
                    val key = "owned_${item.id}"
                    val already = prefs.isUnlocked(key)
                    if (!already) { prefs.unlock(key); grant(item) }
                    else if (item.removesAds) prefs.adsRemoved = true
                    if (!p.isAcknowledged) client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
                }
                if (!restoring) Analytics.log("purchase", "item" to item.id)
            }
        }
    }

    private fun grant(item: StoreItem) {
        prefs.coins += item.coins
        prefs.stockBomb += item.bombs
        if (item.removesAds || item.id == "starter_bundle") prefs.adsRemoved = prefs.adsRemoved || item.removesAds
        onGranted(item)
    }
}
