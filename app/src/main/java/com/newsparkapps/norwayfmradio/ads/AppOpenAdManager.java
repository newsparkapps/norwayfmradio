package com.newsparkapps.norwayfmradio.ads;

import static com.newsparkapps.norwayfmradio.FmConstants.OPEN_AD_CODE;

import android.app.Activity;
import android.app.Application;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.android.libraries.ads.mobile.sdk.appopen.AppOpenAd;
import com.google.android.libraries.ads.mobile.sdk.appopen.AppOpenAdEventCallback;
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback;
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest;
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError;
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError;

public class AppOpenAdManager {
    private static final String TAG = "AppOpenAdManager";
    // App Open ads expire after 4 hours.
    private static final long AD_EXPIRATION_TIME = 4 * 60 * 60 * 1000L;
    // Retry only after this delay.
    private static final long RETRY_DELAY = 10 * 1000L; // 10 seconds
    private final Application application;
    private AppOpenAd appOpenAd;
    private boolean isLoadingAd = false;
    private boolean isShowingAd = false;
    private long loadTime = 0L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable retryRunnable;
    public AppOpenAdManager(Application application) {
        this.application = application;
    }


    // =========================================================
    // CHECK AD AVAILABILITY
    // =========================================================

    /**
     * Returns true if an App Open ad is available
     * and has not expired.
     */
    public boolean isAdAvailable() {
        if (appOpenAd == null) {
            return false;
        }
        long elapsedTime = SystemClock.elapsedRealtime() - loadTime;
        if (elapsedTime >= AD_EXPIRATION_TIME) {
            Log.d(TAG, "App Open ad expired");
            clearLoadedAd();
            return false;
        }
        return true;
    }


    // =========================================================
    // CHECK SHOWING
    // =========================================================
    public boolean isShowingAd() {
        return isShowingAd;
    }


    // =========================================================
    // CHECK LOADING
    // =========================================================
    public boolean isLoadingAd() {
        return isLoadingAd;
    }


    // =========================================================
    // LOAD AD
    // =========================================================
    /**
     * Loads an App Open ad if one isn't already
     * loading or available.
     */
    public void loadAd() {
        /*
         * Do not load another ad while one is
         * already being loaded.
         */
        if (isLoadingAd) {
            Log.d(TAG,"App Open ad already loading");
            return;
        }

        /*
         * Do not load another ad if a valid ad
         * is already available.
         */
        if (isAdAvailable()) {
            Log.d(TAG,"App Open ad already available");
            return;
        }

        /*
         * Cancel any previous retry.
         */
        cancelRetry();
        isLoadingAd = true;
        Log.d(TAG,"Requesting App Open ad: "+ OPEN_AD_CODE);
        AppOpenAd.load(new AdRequest.Builder(OPEN_AD_CODE).build(),
                new AdLoadCallback<AppOpenAd>() {
                    @Override
                    public void onAdLoaded(@NonNull AppOpenAd ad) {
                        Log.d(TAG,"App Open ad loaded successfully");
                        /*
                         * Store the new ad.
                         */
                        appOpenAd = ad;
                        /*
                         * Record load time.
                         */
                        loadTime = SystemClock.elapsedRealtime();
                        isLoadingAd = false;
                        /*
                         * Cancel pending retry.
                         */
                        cancelRetry();
                    }


                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError error) {
                        isLoadingAd = false;
                        appOpenAd = null;
                        loadTime = 0L;
                        Log.e(TAG,"App Open ad failed to load: "
                                        + error.getCode()
                                        + " | "
                                        + error.getMessage()
                        );
                        /*
                         * Schedule a controlled retry.
                         */
                        scheduleRetry();
                    }
                }
        );
    }

    // =========================================================
    // LOAD IF NEEDED
    // =========================================================

    /**
     * Loads an ad only when required.
     */
    public void loadIfNeeded() {
        if (isLoadingAd) {
            return;
        }
        if (isAdAvailable()) {
            return;
        }
        loadAd();
    }

    // =========================================================
    // RETRY
    // =========================================================

    private void scheduleRetry() {
        /*
         * Don't create multiple retry callbacks.
         */
        if (retryRunnable != null) {
            return;
        }
        retryRunnable = () -> {
            retryRunnable = null;
            Log.d(TAG,"Retrying App Open ad load");
            loadAd();
        };

        handler.postDelayed(retryRunnable,RETRY_DELAY);
        Log.d(TAG,"App Open retry scheduled in "
                        + (RETRY_DELAY / 1000)
                        + " seconds"
        );
    }

    private void cancelRetry() {
        if (retryRunnable != null) {
            handler.removeCallbacks(retryRunnable);
            retryRunnable = null;
        }
    }


    // =========================================================
    // SHOW AD
    // =========================================================

    /**
     * Shows the App Open ad if available.
     *
     * If no ad is available, this method simply returns.
     *
     * This is important because your MyApp class can then
     * decide whether to show your own house ad.
     */
    public void showAdIfAvailable(@NonNull Activity activity) {
        /*
         * Validate Activity.
         */
        if (activity.isFinishing()) {
            Log.d(TAG,"Activity is finishing");
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            if (activity.isDestroyed()) {
                Log.d(TAG,"Activity is destroyed");
                return;
            }
        }

        /*
         * Don't show another App Open ad while
         * one is already showing.
         */
        if (isShowingAd) {
            Log.d(TAG,"App Open ad is already showing");
            return;
        }

        /*
         * Check availability.
         */
        if (!isAdAvailable()) {
            Log.d(TAG,"App Open ad is not available");
            /*
             * Start loading for the next opportunity.
             */
            loadIfNeeded();
            return;
        }

        /*
         * Store reference locally.
         * This prevents the callback from accidentally
         * working with a different ad later.
         */
        final AppOpenAd ad = appOpenAd;
        if (ad == null) {
            Log.d(TAG,"App Open ad became null");
            loadIfNeeded();
            return;
        }

        /*
         * Set fullscreen callbacks.
         */
        ad.setAdEventCallback(new AppOpenAdEventCallback() {
                    @Override
                    public void onAdShowedFullScreenContent() {
                        Log.d(TAG,"App Open ad showed");
                        isShowingAd = true;
                    }

                    @Override
                    public void onAdImpression() {
                        Log.d(TAG,"App Open ad impression recorded");
                    }

                    @Override
                    public void onAdClicked() {
                        Log.d(TAG,"App Open ad clicked");
                    }

                    @Override
                    public void onAdDismissedFullScreenContent() {
                        Log.d(TAG,"App Open ad dismissed");
                        /*
                         * Ad has been consumed.
                         */
                        isShowingAd = false;
                        clearLoadedAd();
                        /*
                         * Preload the next App Open ad.
                         */
                        loadIfNeeded();
                    }

                    @Override
                    public void onAdFailedToShowFullScreenContent(@NonNull FullScreenContentError error) {
                        Log.e(TAG,"App Open ad failed to show: "+ error.getMessage());
                        isShowingAd = false;
                        clearLoadedAd();
                        /*
                         * Try loading another ad.
                         */
                        loadIfNeeded();
                    }
                }
        );

        /*
         * Remove the ad from the available pool BEFORE
         * showing it.
         * The ad can only be used once.
         */
        appOpenAd = null;
        loadTime = 0L;


        /*
         * Mark as showing immediately before show().
         * This prevents another lifecycle event from
         * attempting to show another ad.
         */
        isShowingAd = true;
        try {
            ad.show(activity);
        } catch (Exception e) {
            Log.e(TAG,"Exception while showing App Open ad",e);
            isShowingAd = false;
            /*
             * Ad was consumed/invalidated.
             */
            try {
                ad.destroy();
            } catch (Exception ignored) {
            }
            /*
             * Load another ad.
             */
            loadIfNeeded();
        }
    }

    // CLEAR LOADED AD
    private void clearLoadedAd() {
        if (appOpenAd != null) {
            try {
                appOpenAd.destroy();
            } catch (Exception e) {
                Log.w(TAG,"Error destroying App Open ad",e);
            }
        }
        appOpenAd = null;
        loadTime = 0L;
    }

    // CLEAR EVERYTHING
    public void clear() {
        Log.d(TAG,"Clearing App Open Ad Manager");
        cancelRetry();
        clearLoadedAd();
        isLoadingAd = false;
        isShowingAd = false;
    }
}