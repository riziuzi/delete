package com.riziuzi.bamboo.pay

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.notify.Notes
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.security.MessageDigest
import java.time.Period

/**
 * Bamboo Pro, paid through Google Play: one subscription ([PRODUCT]) with two base plans ([YEAR], [MONTH]), each with a
 * free trial as an offer. Everything that is shown (price, length of the trial) comes from Google, because it differs
 * from country to country, and somebody who had the trial once does not get it again.
 *
 * An app that did not come from the Play Store cannot sell anything: there the coaches open for free, as a preview.
 */
object Pro {
    const val PRODUCT = "pro"
    const val YEAR = "yearly"
    const val MONTH = "monthly"

    /** How many days before the first payment the reminder comes. */
    const val REMIND_DAYS = 2
    private const val DAY = 86_400_000L

    /** What the payment page has to show. */
    enum class Step(val key: String) { NOTHING(""), OPEN("open"), WAITS("wait"), DONE("done"), FAILED("fail"), BACK("back") }

    /** One price of Google's list: [micros] 0 is a free trial that lasts [period]. */
    data class Phase(val price: String, val micros: Long, val currency: String, val period: String)
    data class Offer(val plan: String, val id: String?, val token: String, val phases: List<Phase>)

    /** What one plan costs this person: the price after the trial, and the days of the trial (0: no trial any more). */
    data class Plan(val price: String, val micros: Long, val currency: String, val trialDays: Int, val token: String)

    /** Goes up whenever something changed, so that the open page is drawn again. */
    val changed = MutableStateFlow(0)
    @Volatile var step = Step.NOTHING
        private set
    @Volatile private var plans: Map<String, Plan> = emptyMap()
    @Volatile private var details: ProductDetails? = null
    @Volatile private var owned: Purchase? = null
    private var client: BillingClient? = null

    // ---------------------------------------------------------------- the rules, without Google's library

    /** "P7D", "P1W" or "P1M" in days. */
    fun days(period: String): Int = runCatching { Period.parse(period).let { it.years * 365 + it.months * 30 + it.days } }.getOrDefault(0)

    /** For each plan the offer with the longest free trial that Google still allows this person, or the plain price. */
    fun best(offers: List<Offer>): Map<String, Plan> = offers.filter { it.phases.isNotEmpty() }.groupBy { it.plan }.mapValues { (_, l) ->
        fun trial(o: Offer) = o.phases.first().takeIf { it.micros == 0L && o.phases.size > 1 }?.let { days(it.period) } ?: 0
        val o = l.maxWith(compareBy({ trial(it) }, { it.id == null }))
        o.phases.last().let { Plan(tidy(it.price), it.micros, it.currency, trial(o), o.token) }
    }

    /** "₹299.00" is read as "₹299"; "$2.49" stays as it is. */
    fun tidy(price: String): String = price.replace(Regex("[.,]00(?=\\D*$)"), "")

    /** The yearly price for one month, rounded, with the sign of the currency that Google's own price carries. */
    fun perMonth(p: Plan): String {
        val v = p.micros / 12.0 / 1_000_000
        val n = if (v >= 10) Math.round(v).toString() else String.format(java.util.Locale.US, "%.2f", v)
        val sign = p.price.filterNot { it.isDigit() || it == '.' || it == ',' || it.isWhitespace() || it == '\u00a0' }
        return if (p.price.firstOrNull()?.isDigit() == true) "$n $sign" else sign + n
    }

    fun firstPayment(boughtAt: Long, trialDays: Int): Long = boughtAt + trialDays * DAY

    // ---------------------------------------------------------------- the code for the reviewers of Google Play

    /** Small letters, spaces and lines between the groups make no difference. */
    fun clean(typed: String): String = typed.uppercase(java.util.Locale.ROOT).filter { it in '0'..'9' || it in 'A'..'Z' }

    /** Is this the code? [secret] is "salt:hash". An app without one accepts nothing. */
    fun fits(typed: String, secret: String): Boolean {
        val (salt, hash) = secret.split(":").takeIf { it.size == 2 && it[0].isNotEmpty() && it[1].length == 64 } ?: return false
        val mine = MessageDigest.getInstance("SHA-256").digest((salt + clean(typed)).toByteArray()).joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(mine.toByteArray(), hash.toByteArray())
    }

    private fun secret(ctx: Context): String = ctx.getString(R.string.reviewer)

    /** Android never copies this folder, neither to the Google account nor to a new phone: the code counts only where it was typed. */
    private fun mark(ctx: Context) = File(ctx.noBackupFilesDir, "procode")

    /** The mark holds the hash, so that another code in a later build ends the old one. */
    private fun coded(ctx: Context): Boolean = secret(ctx).let { s -> s.isNotEmpty() && runCatching { mark(ctx).readText() == s }.getOrDefault(false) }

    /** Opens Pro on this phone if the code is right. Nothing is asked from the internet, and the code is not kept. */
    fun redeem(ctx: Context, typed: String): Boolean {
        val s = secret(ctx)
        if (!fits(typed, s) || runCatching { mark(ctx).writeText(s) }.isFailure) return false
        VoiceLog.add("pay:code")
        changed.value++
        return true
    }

    /** Locks again what the code has opened. */
    fun forget(ctx: Context) { mark(ctx).delete(); changed.value++ }

    /** Paid, or opened with the code. What Google says about the payment never touches the code. */
    fun open(ctx: Context): Boolean = Choices.flag(ctx, "pro") || coded(ctx)

    /** For the pages: 0 this app knows no code, 1 a code can be typed, 2 the code has opened Pro. A payment comes first. */
    private fun code(ctx: Context): Int = if (secret(ctx).isEmpty()) 0 else if (!Choices.flag(ctx, "pro") && coded(ctx)) 2 else 1

    // ---------------------------------------------------------------- what the pages read

    /** Only an app from the Play Store can sell. */
    fun sells(ctx: Context): Boolean = runCatching {
        val pm = ctx.packageManager
        @Suppress("DEPRECATION")
        val by = if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(ctx.packageName).installingPackageName else pm.getInstallerPackageName(ctx.packageName)
        by == "com.android.vending"
    }.getOrDefault(false)

    fun state(ctx: Context): Map<String, Any?> = mapOf(
        "real" to if (sells(ctx)) 1 else 0, "st" to step.key, "plan" to Choices.text(ctx, "proplan", YEAR),
        "year" to plans[YEAR]?.price, "month" to plans[MONTH]?.price, "permonth" to plans[YEAR]?.let(::perMonth),
        "trialyear" to plans[YEAR]?.trialDays, "trialmonth" to plans[MONTH]?.trialDays,
        "first" to Choices.time(ctx, "profirst").takeIf { it > System.currentTimeMillis() }, "ends" to if (Choices.flag(ctx, "proends")) 1 else 0, "code" to code(ctx),
    )

    private fun go(s: Step) { step = s; changed.value++ }

    /** The page was opened anew: what happened the last time is no longer shown. */
    fun fresh() { if (step != Step.WAITS) step = Step.NOTHING }

    // ---------------------------------------------------------------- Google Play

    private fun connected(ctx: Context, then: (BillingClient?) -> Unit) {
        val app = ctx.applicationContext
        val c = client ?: BillingClient.newBuilder(app).setListener { r, l -> bought(app, r, l) }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection().build().also { client = it }
        if (c.isReady) return then(c)
        c.startConnection(object : BillingClientStateListener {
            private var told = false
            private fun tell(x: BillingClient?) { if (!told) { told = true; then(x) } }
            override fun onBillingSetupFinished(r: BillingResult) = tell(c.takeIf { r.responseCode == BillingResponseCode.OK })
            override fun onBillingServiceDisconnected() = tell(null)
        })
    }

    /** Asks Google what is paid for and what it costs. Called when the app opens; without an answer everything stays as it was. */
    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        if (!sells(app)) return
        connected(app) { c ->
            if (c == null) return@connected
            c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()) { r, l ->
                if (r.responseCode == BillingResponseCode.OK) paid(app, l)
            }
            prices(c) { changed.value++ }
        }
    }

    private fun prices(c: BillingClient, then: () -> Unit) {
        val q = QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(BillingClient.ProductType.SUBS).build()
        c.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(q)).build()) { r, found ->
            if (r.responseCode == BillingResponseCode.OK) {
                details = found.productDetailsList.firstOrNull()
                plans = best(details?.subscriptionOfferDetails.orEmpty().map { o ->
                    Offer(o.basePlanId, o.offerId, o.offerToken, o.pricingPhases.pricingPhaseList.map { Phase(it.formattedPrice, it.priceAmountMicros, it.priceCurrencyCode, it.billingPeriod) })
                })
            } else VoiceLog.add("pay:prices:${r.responseCode}")
            then()
        }
    }

    /** Opens Google's payment window for [plan]. */
    fun buy(activity: Activity, plan: String) {
        val app = activity.applicationContext
        go(Step.OPEN)
        connected(app) { c ->
            if (c == null) return@connected go(Step.FAILED)
            prices(c) {
                val d = details
                val p = plans[plan]
                activity.runOnUiThread {
                    if (d == null || p == null) { VoiceLog.add("pay:nothing-to-sell"); return@runOnUiThread go(Step.FAILED) }
                    Choices.setText(app, "prochosen", plan)
                    val product = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).setOfferToken(p.token).build()
                    val flow = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(product))
                    // From monthly to yearly or back: the new price begins when the paid time is over.
                    owned?.takeIf { it.purchaseState == Purchase.PurchaseState.PURCHASED }?.let {
                        flow.setSubscriptionUpdateParams(
                            BillingFlowParams.SubscriptionUpdateParams.newBuilder().setOldPurchaseToken(it.purchaseToken)
                                .setSubscriptionReplacementMode(BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.WITHOUT_PRORATION).build(),
                        )
                    }
                    val r = c.launchBillingFlow(activity, flow.build())
                    if (r.responseCode != BillingResponseCode.OK) { VoiceLog.add("pay:open:${r.responseCode}"); go(Step.FAILED) }
                }
            }
        }
    }

    /** What Google says after its window closed, or later, when a slow payment came through. */
    private fun bought(app: Context, r: BillingResult, l: List<Purchase>?) {
        VoiceLog.add("pay:result:${r.responseCode}")
        when (r.responseCode) {
            BillingResponseCode.OK -> if (l == null) refresh(app) else {
                val mine = l.filter { p -> p.productsList.any { it.productId == PRODUCT } }
                when {
                    mine.any { it.purchaseState == Purchase.PurchaseState.PURCHASED } -> {
                        val plan = Choices.text(app, "prochosen", YEAR)
                        Choices.setText(app, "proplan", plan)
                        plans[plan]?.let { Choices.setText(app, "proprice", it.price) }
                        paid(app, mine, fresh = true)
                        go(Step.DONE)
                    }
                    mine.any { it.purchaseState == Purchase.PurchaseState.PENDING } -> go(Step.WAITS)
                    else -> go(Step.BACK)
                }
            }
            BillingResponseCode.USER_CANCELED -> go(Step.BACK)
            BillingResponseCode.ITEM_ALREADY_OWNED -> { refresh(app); go(Step.DONE) }
            else -> go(Step.FAILED)
        }
    }

    /** The coaches are open while Google says so. A purchase that is not confirmed within three days is paid back by Google. */
    private fun paid(app: Context, l: List<Purchase>, fresh: Boolean = false) {
        val p = l.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isSuspended && it.productsList.any { q -> q.productId == PRODUCT } }
        owned = p
        val renews = p?.productsList?.firstOrNull { it.productId == PRODUCT }?.isAutoRenewing != false
        Choices.setFlag(app, "pro", p != null)
        Choices.setFlag(app, "proends", p != null && !renews)
        if (p == null) { remind(app, 0L); Choices.setTime(app, "profirst", 0L) } else {
            if (fresh) Choices.setTime(app, "profirst", plans[Choices.text(app, "proplan", YEAR)]?.trialDays?.takeIf { it > 0 }?.let { firstPayment(p.purchaseTime, it) } ?: 0L)
            remind(app, if (renews) Choices.time(app, "profirst") else 0L)
            if (!p.isAcknowledged) client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { VoiceLog.add("pay:confirmed:${it.responseCode}") }
            // A slow payment has come through while the page still waits.
            if (step == Step.WAITS) step = Step.DONE
        }
        changed.value++
    }

    /** Google's own page to change the way of paying or to cancel. */
    fun manage(ctx: Context) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions?sku=$PRODUCT&package=${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }.onFailure { VoiceLog.add("pay:manage-failed") }
    }

    // ---------------------------------------------------------------- the reminder before the first payment

    /** Sets the reminder, or takes it away ([first] 0). Also after a restart of the phone. */
    fun remind(ctx: Context, first: Long = if (Choices.flag(ctx, "pro") && !Choices.flag(ctx, "proends")) Choices.time(ctx, "profirst") else 0L) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, 7300, Intent(ctx, ProReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val at = first - REMIND_DAYS * DAY
        if (first <= System.currentTimeMillis()) { am.cancel(pi); return }
        if (Choices.time(ctx, "proreminded") == first) return
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, maxOf(at, System.currentTimeMillis() + 1_000L), pi) }
    }
}

/** Two days before the first payment. */
class ProReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val first = Choices.time(app, "profirst")
        if (first <= System.currentTimeMillis() || !Choices.flag(app, "pro") || Choices.flag(app, "proends")) return
        Choices.setTime(app, "proreminded", first)
        Notes.payment(app, first)
    }
}
