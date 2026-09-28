package com.newsparkapps.norwayfmradio.ads;

import android.app.Activity;
import android.app.Application;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;

import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback;
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest;
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError;
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError;
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAd;
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdEventCallback;

public class InterstitialAdManager {
    private static final String TAG = "InterstitialAdManager";
    private static final long RETRY_DELAY_MS = 10000L;
    private static volatile InterstitialAdManager instance;
    private Application application;
    private String adUnitId;
    private InterstitialAd interstitialAd;
    private boolean isLoading = false;
    private boolean isShowing = false;
    private boolean retryScheduled = false;
    private Runnable retryRunnable;
    private final Handler handler = new Handler(Looper.getMainLooper());

    // =========================================================
    // CONSTRUCTOR
    // =========================================================
    private InterstitialAdManager() {
    }

    // =========================================================
    // SINGLETON
    // =========================================================

    public static InterstitialAdManager getInstance() {
        if (instance == null) {
            synchronized (InterstitialAdManager.class) {
                if (instance == null) {
                    instance =
                            new InterstitialAdManager();
                }
            }
        }
        return instance;
    }


    // =========================================================
    // INITIALIZE
    // =========================================================
    public synchronized void initialize(@NonNull Application application, @NonNull String adUnitId) {
        /*
         * Already initialized.
         */
        if (this.application != null) {
            Log.d(TAG,"Already initialized");
            return;
        }
        this.application = application;
        this.adUnitId = adUnitId;
        Log.d(TAG,"InterstitialAdManager initialized");
    }


    // =========================================================
    // LOAD IF NEEDED
    // =========================================================
    @MainThread
    public void loadIfNeeded() {
        if (application == null) {
            Log.w(TAG,"Manager not initialized");
            return;
        }
        /*
         * Already have an ad.
         */
        if (interstitialAd != null) {
            Log.d(TAG,"Interstitial already available");
            return;
        }

        /*
         * Already loading.
         */
        if (isLoading) {
            Log.d(TAG,"Interstitial already loading");
            return;
        }
        load();
    }


    // =========================================================
    // LOAD
    // =========================================================
    @MainThread
    private void load() {
        if (application == null) {
            return;
        }

        if (adUnitId == null || adUnitId.trim().isEmpty()) {
            Log.e(TAG,"Invalid interstitial ad unit ID");
            return;
        }

        /*
         * Prevent duplicate loading.
         */
        if (isLoading) {
            return;
        }
        isLoading = true;
        Log.d(TAG,"Loading interstitial: "+ adUnitId);
        InterstitialAd.load(new AdRequest.Builder(adUnitId).build(),
                new AdLoadCallback<InterstitialAd>() {
                    @Override
                    public void onAdLoaded(@NonNull InterstitialAd ad) {
                        Log.d(TAG,"Interstitial loaded");
                        isLoading = false;
                        retryScheduled = false;
                        cancelRetry();
                        interstitialAd = ad;
                        setFullScreenContentCallback(ad);
                    }


                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError error) {
                        Log.e(TAG,"Interstitial failed to load: "+ error.getCode()
                                        + " | "
                                        + error.getMessage()
                        );
                        isLoading = false;
                        interstitialAd = null;
                        scheduleRetry();
                    }
                }
        );
    }


    // =========================================================
    // FULLSCREEN CALLBACK
    // =========================================================

    private void setFullScreenContentCallback(@NonNull InterstitialAd ad) {
        ad.setAdEventCallback(
                new InterstitialAdEventCallback() {
                    @Override
                    public void onAdShowedFullScreenContent() {
                        Log.d(TAG,"Interstitial showed");
                        isShowing = true;
                    }

                    @Override
                    public void onAdDismissedFullScreenContent() {
                        Log.d(TAG,"Interstitial dismissed");
                        isShowing = false;

                        /*
                         * The ad has been consumed.
                         */
                        interstitialAd = null;

                        /*
                         * Immediately preload the
                         * next interstitial.
                         */
                        loadIfNeeded();
                    }


                    @Override
                    public void onAdFailedToShowFullScreenContent(@NonNull FullScreenContentError error) {
                        Log.e(TAG,"Interstitial failed to show: "+ error.getMessage());
                        isShowing = false;
                        interstitialAd = null;
                        loadIfNeeded();
                    }


                    @Override
                    public void onAdImpression() {
                        Log.d(TAG,"Interstitial impression");
                    }


                    @Override
                    public void onAdClicked() {
                        Log.d(TAG,"Interstitial clicked");
                    }
                }
        );
    }


    // =========================================================
    // RETRY
    // =========================================================

    private void scheduleRetry() {
        /*
         * Don't schedule multiple retries.
         */
        if (retryScheduled) {
            Log.d(TAG,"Retry already scheduled");
            return;
        }
        retryScheduled = true;
        cancelRetry();
        retryRunnable = () -> {
            retryRunnable = null;
            retryScheduled = false;
            Log.d(TAG,"Retrying interstitial load");
            loadIfNeeded();
        };
        handler.postDelayed(
                retryRunnable,
                RETRY_DELAY_MS
        );


        Log.d(TAG,"Interstitial retry scheduled in "
                        + (RETRY_DELAY_MS / 1000)
                        + " seconds"
        );
    }


    private void cancelRetry() {
        if (retryRunnable != null) {
            handler.removeCallbacks(
                    retryRunnable
            );
            retryRunnable = null;
        }
    }


    // =========================================================
    // SHOW
    // =========================================================

    @MainThread
    public boolean showIfAvailable(
            @NonNull Activity activity) {
        /*
         * Activity validation.
         */
        if (activity.isFinishing()) {
            Log.d(TAG,"Activity is finishing");
            return false;
        }

        if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.JELLY_BEAN_MR1
                && activity.isDestroyed()) {
            Log.d(TAG,"Activity is destroyed");
            return false;
        }


        /*
         * Another interstitial is already showing.
         */
        if (isShowing) {
            Log.d(TAG,"Interstitial already showing");
            return false;
        }

        /*
         * Get the current ad.
         */
        InterstitialAd ad = interstitialAd;
        if (ad == null) {
            Log.d(TAG,"No interstitial available");
            /*
             * Start loading for next opportunity.
             */
            loadIfNeeded();
            return false;
        }

        /*
         * Remove from available pool immediately.
         *
         * An interstitial can only be shown once.
         */
        interstitialAd = null;
        /*
         * Mark as showing.
         */
        isShowing = true;
        try {
            ad.show(activity);
            Log.d(TAG,"Showing interstitial");
            return true;
        } catch (Exception e) {
            Log.e(
                    TAG,
                    "Exception while showing interstitial",
                    e
            );
            isShowing = false;
            /*
             * The ad is no longer usable.
             */
            try {
                ad.destroy();
            } catch (Exception ignored) {
            }
            /*
             * Load replacement.
             */
            loadIfNeeded();
            return false;
        }
    }


    // =========================================================
    // STATUS
    // =========================================================
    public boolean isLoading() {
        return isLoading;
    }

    public boolean isAdAvailable() {
        return interstitialAd != null;
    }

    public boolean isShowing() {
        return isShowing;
    }


    // =========================================================
    // CLEAR
    // =========================================================
    public synchronized void clear() {
        Log.d(TAG,"Clearing InterstitialAdManager");
        cancelRetry();
        handler.removeCallbacksAndMessages(null);
        if (interstitialAd != null) {
            try {
                interstitialAd.destroy();
            } catch (Exception e) {
                Log.w(
                        TAG,
                        "Error destroying interstitial",
                        e
                );
            }
        }
        interstitialAd = null;
        isLoading = false;
        isShowing = false;
        retryScheduled = false;
        application = null;
        adUnitId = null;
    }
}