package com.igprod.solaris.core.pro

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.edit
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Nasvue Pro: the one-time, lifetime product of Play Console (USD 14.99). */
const val PRO_PRODUCT_ID = "nasdeck_pro_lifetime"

/**
 * Pro's free trial: every Pro feature for the first days after the install. Google
 * Play gives free trials to subscriptions only, and Pro is bought once, so the app keeps the trial itself. It counts
 * from the install time Android keeps: clearing the app's data does not start it again, and a clock set back before
 * the install ends it.
 */
const val TRIAL_DAYS = 7

/**
 * What this phone may use. [Checking] until Google Play first answers, when no earlier answer is kept. [Trial]: Pro's
 * free trial, [TRIAL_DAYS] days from the install.
 */
enum class Plan { Checking, Free, Trial, Pro }

/** Something the Pro page tells: a payment Google Play still waits for, Play out of reach, a failed purchase, or thanks. */
enum class ProNote { Pending, Unavailable, Failed, Thanks }

/** [trialDays]: the days of the free trial left, a started day counted; 0 when it is over. */
data class ProState(val plan: Plan, val price: String? = null, val note: ProNote? = null, val trialDays: Int = 0)

/**
 * Nasvue Pro through Google Play Billing. The purchase belongs to the Google Play account that made it:
 * Play restores it on any phone signed in to that account and on no other, and there is no code or file
 * to hand on. Every start asks Play again. Between Play's answers the phone keeps the purchase as Play
 * signed it, and checks that signature again on each start: a changed file unlocks nothing.
 */
class ProStore private constructor(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val genuine = Tamper.isGenuine(context)
    private val installedAt = installedAt(context)
    private val _state = MutableStateFlow(firstState())
    val state: StateFlow<ProState> = _state.asStateFlow()

    /**
     * Whether Pro features work now: on Nasvue Pro, during its free trial, and in debug builds while the owner tests
     * them ([proForTesting]).
     */
    val unlocked: Boolean get() = state.value.plan.let { it == Plan.Pro || it == Plan.Trial } || proInDemo.value || proForTesting

    private val _asked = MutableStateFlow(false)

    /** True from a Pro action tapped on the free plan until the app has opened the Pro page ([answered]). */
    val asked: StateFlow<Boolean> = _asked.asStateFlow()

    private var details: ProductDetails? = null
    private var buying = false
    private val client = BillingClient.newBuilder(context)
        // A listener of its own: Billing's types stay inside this module.
        .setListener { result, _ -> purchasesUpdated(result) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    /** Asks Google Play what this account owns, and the price. Safe to call again (every start, "Restore"). */
    fun refresh() {
        if (client.isReady) {
            scope.launch { read() }
            return
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingResponseCode.OK) scope.launch { read() } else settle(null)
            }

            // The client reconnects by itself (enableAutoServiceReconnection).
            override fun onBillingServiceDisconnected() = Unit
        })
    }

    /** Opens Google Play's purchase sheet for Pro. */
    fun buy(activity: Activity) {
        val product = details
        if (product == null) {
            _state.update { it.copy(note = ProNote.Unavailable) }
            refresh()
            return
        }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product).build()))
            .build()
        buying = true
        val result = client.launchBillingFlow(activity, params)
        if (result.responseCode != BillingResponseCode.OK) {
            buying = false
            _state.update { it.copy(note = if (result.responseCode == BillingResponseCode.ITEM_ALREADY_OWNED) null else ProNote.Failed) }
            if (result.responseCode == BillingResponseCode.ITEM_ALREADY_OWNED) refresh()
        }
    }

    /** A Pro action was tapped on the free plan: the app opens the Pro page. */
    fun ask() {
        _asked.value = true
    }

    /** The app opened the Pro page for the last [ask]. */
    fun answered() {
        _asked.value = false
    }

    fun noteShown() = _state.update { it.copy(note = null) }

    /** Play's answer to the purchase sheet; the purchases are read again from Play either way. */
    private fun purchasesUpdated(result: BillingResult) {
        when (result.responseCode) {
            BillingResponseCode.OK, BillingResponseCode.ITEM_ALREADY_OWNED -> scope.launch { read() }
            BillingResponseCode.USER_CANCELED -> buying = false
            else -> {
                buying = false
                _state.update { it.copy(note = ProNote.Failed) }
            }
        }
    }

    private suspend fun read() {
        val owned = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(ProductType.INAPP).build())
        settle(if (owned.billingResult.responseCode == BillingResponseCode.OK) owned.purchasesList else null)
        if (details == null) {
            val product = QueryProductDetailsParams.Product.newBuilder().setProductId(PRO_PRODUCT_ID).setProductType(ProductType.INAPP).build()
            val found = client.queryProductDetails(QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build())
            details = found.productDetailsList.orEmpty().firstOrNull()
            _state.update { it.copy(price = details?.oneTimePurchaseOfferDetails?.formattedPrice) }
        }
    }

    /**
     * Takes Google Play's answer: [purchases] is null when Play did not answer, and then the last answer stands (a trial
     * that has ended meanwhile gives way to the free plan).
     */
    private fun settle(purchases: List<Purchase>?) {
        val trialDays = trialDays()
        if (purchases == null) {
            _state.update {
                if (it.plan == Plan.Checking || it.plan == Plan.Trial) it.copy(plan = planWith(Plan.Free, trialDays), trialDays = trialDays) else it
            }
            return
        }
        val pro = purchases.firstOrNull { planOf(listOf(it.owned()), genuine) == Plan.Pro }
        val plan = planWith(if (pro != null) Plan.Pro else Plan.Free, trialDays)
        val pending = purchases.any { PRO_PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PENDING }
        prefs.edit {
            if (pro != null) putString(KEY_PURCHASE, pro.originalJson).putString(KEY_SIGNATURE, pro.signature)
            else remove(KEY_PURCHASE).remove(KEY_SIGNATURE)
        }
        val thanks = buying && plan == Plan.Pro
        if (plan == Plan.Pro || !pending) buying = false
        _state.update {
            it.copy(
                plan = plan,
                trialDays = trialDays,
                note = when {
                    thanks -> ProNote.Thanks
                    pending && plan != Plan.Pro -> ProNote.Pending
                    else -> it.note
                },
            )
        }
        // Google Play refunds a purchase that is not acknowledged within three days.
        purchases.filter { PRO_PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isAcknowledged }
            .forEach { purchase ->
                scope.launch { client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()) }
            }
    }

    /** Pro kept from Play's last answer; else the trial while it runs, without waiting for Play; else [Plan.Checking]. */
    private fun firstState(): ProState {
        val trialDays = trialDays()
        val plan = planWith(kept(), trialDays)
        return ProState(if (plan == Plan.Free) Plan.Checking else plan, trialDays = trialDays)
    }

    /** The days of the free trial left now; none for a re-signed or patched APK. */
    private fun trialDays(): Int = if (genuine) trialDaysLeft(installedAt, System.currentTimeMillis()) else 0

    /** The plan of the purchase kept from Play's last answer, its signature checked again. */
    private fun kept(): Plan {
        val json = prefs.getString(KEY_PURCHASE, null) ?: return Plan.Free
        val signature = prefs.getString(KEY_SIGNATURE, null) ?: return Plan.Free
        val purchase = runCatching { Purchase(json, signature) }.getOrNull() ?: return Plan.Free
        return planOf(listOf(purchase.owned()), genuine)
    }

    private fun Purchase.owned() =
        Owned(PRO_PRODUCT_ID in products, purchaseState == Purchase.PurchaseState.PURCHASED, Tamper.signedByPlay(originalJson, signature))

    companion object {
        // Left out of backups (res/xml): Google Play restores Pro to the account, never a copied file.
        private const val PREFS = "pro"
        private const val KEY_PURCHASE = "purchase"
        private const val KEY_SIGNATURE = "signature"

        @SuppressLint("StaticFieldLeak") // Holds the application context only.
        @Volatile
        private var instance: ProStore? = null

        fun get(context: Context): ProStore = instance ?: synchronized(this) {
            instance ?: ProStore(context.applicationContext).also { instance = it }
        }
    }
}

/** One purchase as Pro sees it: of the Pro product, paid, and signed by Google Play. */
internal data class Owned(val pro: Boolean, val paid: Boolean, val signed: Boolean)

/** Pro when this APK is [genuine] and one purchase is the Pro product, paid and signed by Google Play. */
internal fun planOf(purchases: List<Owned>, genuine: Boolean): Plan =
    if (genuine && purchases.any { it.pro && it.paid && it.signed }) Plan.Pro else Plan.Free

/** The plan with what Google Play says was [bought]: Pro when bought, else the free trial while it runs, else free. */
internal fun planWith(bought: Plan, trialDays: Int): Plan = when {
    bought == Plan.Pro -> Plan.Pro
    trialDays > 0 -> Plan.Trial
    else -> Plan.Free
}

/**
 * The days of the free trial left at [now] for an app installed at [installedAt], a started day counted: [TRIAL_DAYS]
 * right after the install, 0 once the trial is over, when the install time is unknown, or when the clock is set back
 * before the install.
 */
internal fun trialDaysLeft(installedAt: Long, now: Long): Int {
    if (installedAt <= 0L || now < installedAt) return 0
    val left = installedAt + TRIAL_DAYS * DAY_MS - now
    return if (left <= 0L) 0 else ((left + DAY_MS - 1) / DAY_MS).toInt()
}

private const val DAY_MS = 86_400_000L

/** When the app was first installed on this phone (an update keeps it, a new install starts it again); 0 if unknown. */
private fun installedAt(context: Context): Long = runCatching {
    val pm = context.packageManager
    if (Build.VERSION.SDK_INT >= 33) {
        pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0)).firstInstallTime
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(context.packageName, 0).firstInstallTime
    }
}.getOrDefault(0L)
