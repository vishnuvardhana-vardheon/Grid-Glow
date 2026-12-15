package com.vardheon.gridglow.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.vardheon.gridglow.BuildConfig
import com.vardheon.gridglow.data.Prefs
import com.vardheon.gridglow.online.Analytics
import com.vardheon.gridglow.online.RemoteSettings
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AdMob with Google's User Messaging Platform consent (GDPR/EEA, UK, US states).
 * Placement policy: banner on menus only (never over the board), an interstitial
 * at most every N finished games with a cooldown, and opt-in rewarded ads.
 */
class AdsManager(private val appContext: Context, private val prefs: Prefs) {
    private lateinit var consent: ConsentInformation
    private val started = AtomicBoolean(false)
    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private var loadingRewarded = false
    var onRewardedReadyChanged: ((Boolean) -> Unit)? = null

    val rewardedReady get() = rewarded != null
    val showsAds get() = !prefs.adsRemoved

    /** Call from MainActivity.onCreate. Shows the consent form when required. */
    fun gatherConsent(activity: Activity) {
        consent = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder().build()
        consent.requestConsentInfoUpdate(activity, params, {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { err ->
                if (err != null) Log.w("GridGlow", "Consent form: ${err.message}")
                if (consent.canRequestAds()) startAds()
                Analytics.setConsent(consent.canRequestAds())
            }
        }, { err -> Log.w("GridGlow", "Consent update failed: ${err.message}") })
        // Consent from a previous session lets ads start immediately.
        if (consent.canRequestAds()) startAds()
    }

    val privacyOptionsRequired: Boolean
        get() = ::consent.isInitialized &&
            consent.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { }
    }

    private fun startAds() {
        if (!started.compareAndSet(false, true)) return
        MobileAds.initialize(appContext) {
            loadInterstitial()
            loadRewarded()
        }
    }

    private fun request() = AdRequest.Builder().build()

    private fun loadInterstitial() {
        if (!started.get() || !showsAds || interstitial != null) return
        InterstitialAd.load(appContext, BuildConfig.AD_INTERSTITIAL_ID, request(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad }
            override fun onAdFailedToLoad(e: LoadAdError) { interstitial = null }
        })
    }

    private fun loadRewarded() {
        if (!started.get() || rewarded != null || loadingRewarded) return
        loadingRewarded = true
        RewardedAd.load(appContext, BuildConfig.AD_REWARDED_ID, request(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) { rewarded = ad; loadingRewarded = false; onRewardedReadyChanged?.invoke(true) }
            override fun onAdFailedToLoad(e: LoadAdError) { rewarded = null; loadingRewarded = false; onRewardedReadyChanged?.invoke(false) }
        })
    }

    /** Called when a game ends. Shows an interstitial if the frequency cap allows it. */
    fun maybeShowInterstitial(activity: Activity, onDone: () -> Unit) {
        if (!showsAds) { onDone(); return }
        prefs.gamesSinceInterstitial += 1
        val every = RemoteSettings.long("interstitial_every_games", 3).toInt().coerceAtLeast(1)
        val cooldownMs = RemoteSettings.long("interstitial_cooldown_sec", 150) * 1000
        val now = System.currentTimeMillis()
        val ad = interstitial
        // Never show to brand-new players in their first few games.
        if (ad == null || prefs.gamesPlayed < 3 || prefs.gamesSinceInterstitial < every || now - prefs.lastInterstitialAt < cooldownMs) {
            onDone(); loadInterstitial(); return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { interstitial = null; loadInterstitial(); onDone() }
            override fun onAdFailedToShowFullScreenContent(e: com.google.android.gms.ads.AdError) { interstitial = null; loadInterstitial(); onDone() }
        }
        prefs.gamesSinceInterstitial = 0
        prefs.lastInterstitialAt = now
        Analytics.log("ad_interstitial")
        ad.show(activity)
    }

    /** Shows a rewarded ad; [onReward] runs only if the user earned it. */
    fun showRewarded(activity: Activity, placement: String, onReward: () -> Unit, onUnavailable: () -> Unit = {}) {
        val ad = rewarded
        if (ad == null) { loadRewarded(); onUnavailable(); return }
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewarded = null; onRewardedReadyChanged?.invoke(false); loadRewarded()
                if (earned) onReward()
            }
            override fun onAdFailedToShowFullScreenContent(e: com.google.android.gms.ads.AdError) {
                rewarded = null; onRewardedReadyChanged?.invoke(false); loadRewarded(); onUnavailable()
            }
        }
        Analytics.log("ad_rewarded", "placement" to placement)
        ad.show(activity) { earned = true }
    }

    fun onAdsRemoved() { interstitial = null }

    val bannerStarted get() = started.get() && showsAds
}

/** Adaptive anchored banner. Renders nothing when ads are removed or not consented. */
@Composable
fun BannerAd(ads: AdsManager, modifier: Modifier = Modifier) {
    if (!ads.bannerStarted) return
    val width = LocalConfiguration.current.screenWidthDp
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { ctx ->
            AdView(ctx).apply {
                setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(ctx, width))
                adUnitId = BuildConfig.AD_BANNER_ID
                adListener = object : AdListener() {}
                loadAd(AdRequest.Builder().build())
            }
        },
        onRelease = { it.destroy() },
    )
}
