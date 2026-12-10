package com.cockronetwork.baantheme

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.ViewGroup
import android.widget.FrameLayout
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

/**
 * AdMob — ads appear ONLY inside the app (never on icon taps, widgets or the home screen,
 * which Google Play forbids).
 *
 * All unit IDs below are Google's official TEST IDs. Before release, replace them with the
 * real ones from the AdMob console (and the App ID in app/build.gradle.kts).
 */
object Ads {
    private const val BANNER = "ca-app-pub-3940256099942544/9214589741"
    private const val INTERSTITIAL = "ca-app-pub-3940256099942544/1033173712"
    private const val REWARDED = "ca-app-pub-3940256099942544/5224354917"
    private const val APP_OPEN = "ca-app-pub-3940256099942544/9257395921"

    /** at least this long between two full-screen ads */
    private const val FULLSCREEN_GAP_MS = 60_000L

    private var started = false
    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private var lastFullscreen = 0L

    private val disabled get() = Build.FINGERPRINT == "robolectric"

    fun init(c: Context) {
        if (started || disabled) return
        started = true
        try {
            MobileAds.initialize(c.applicationContext) {}
            loadInterstitial(c)
            loadRewarded(c)
        } catch (_: Throwable) {}
    }

    private fun canShowFullscreen() = SystemClock.elapsedRealtime() - lastFullscreen > FULLSCREEN_GAP_MS || lastFullscreen == 0L

    // ---------------------------------------------------------------- banner
    fun banner(a: Activity, container: FrameLayout) {
        if (disabled) return
        init(a)
        try {
            val dm = a.resources.displayMetrics
            val widthDp = (dm.widthPixels / dm.density).toInt()
            val ad = AdView(a)
            ad.adUnitId = BANNER
            ad.setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(a, widthDp))
            container.removeAllViews()
            container.addView(ad, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            ad.loadAd(AdRequest.Builder().build())
        } catch (_: Throwable) {}
    }

    // ---------------------------------------------------------------- app open (when the app starts)
    fun appOpen(a: Activity) {
        if (disabled) return
        init(a)
        val asked = SystemClock.elapsedRealtime()
        try {
            AppOpenAd.load(a, APP_OPEN, AdRequest.Builder().build(), object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    // don't jump in if the user has been using the app for a while already
                    if (a.isFinishing || a.isDestroyed || SystemClock.elapsedRealtime() - asked > 5_000) return
                    lastFullscreen = SystemClock.elapsedRealtime()
                    ad.show(a)
                }

                override fun onAdFailedToLoad(e: LoadAdError) {}
            })
        } catch (_: Throwable) {}
    }

    // ---------------------------------------------------------------- interstitial (after a theme is set up)
    private fun loadInterstitial(c: Context) {
        try {
            InterstitialAd.load(c.applicationContext, INTERSTITIAL, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad }
                override fun onAdFailedToLoad(e: LoadAdError) { interstitial = null }
            })
        } catch (_: Throwable) {}
    }

    /** shows a full-screen ad if one is ready, then runs [then] (always runs, ad or not) */
    fun interstitial(a: Activity, then: () -> Unit) {
        val ad = interstitial
        if (disabled || ad == null || !canShowFullscreen()) {
            then(); if (!disabled && ad == null) loadInterstitial(a); return
        }
        interstitial = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { loadInterstitial(a); then() }
            override fun onAdFailedToShowFullScreenContent(e: AdError) { loadInterstitial(a); then() }
        }
        lastFullscreen = SystemClock.elapsedRealtime()
        ad.show(a)
    }

    // ---------------------------------------------------------------- rewarded (ready for premium themes / gems)
    private fun loadRewarded(c: Context) {
        try {
            RewardedAd.load(c.applicationContext, REWARDED, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) { rewarded = ad }
                override fun onAdFailedToLoad(e: LoadAdError) { rewarded = null }
            })
        } catch (_: Throwable) {}
    }

    fun rewardedReady() = rewarded != null

    /** [onReward] runs only if the user watched to the end */
    fun rewarded(a: Activity, onReward: () -> Unit, onClosed: () -> Unit = {}) {
        val ad = rewarded ?: run { loadRewarded(a); onClosed(); return }
        rewarded = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { loadRewarded(a); onClosed() }
            override fun onAdFailedToShowFullScreenContent(e: AdError) { loadRewarded(a); onClosed() }
        }
        lastFullscreen = SystemClock.elapsedRealtime()
        ad.show(a) { onReward() }
    }
}
