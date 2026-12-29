package com.newsparkapps.norwayfmradio;

import static com.newsparkapps.norwayfmradio.FmConstants.ADMOB_APP_ID;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ProcessLifecycleOwner;

import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.Volley;
import com.google.android.libraries.ads.mobile.sdk.MobileAds;
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;
import com.google.firebase.FirebaseApp;
import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.newsparkapps.norwayfmradio.ads.AppOpenAdManager;
import com.newsparkapps.norwayfmradio.ads.InterstitialAdManager;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class MyApp extends Application implements Application.ActivityLifecycleCallbacks, DefaultLifecycleObserver {
    private static final String TAG = "MyApp";
    private static MyApp instance;
    private AppOpenAdManager appOpenAdManager;
    private RequestQueue requestQueue;
    private WeakReference<Activity> currentActivityRef;
    private Activity currentActivity;
    private ConsentInformation consentInformation;
    private boolean consentInfoReady = false;
    private boolean consentFormHandled = false;
    private boolean mobileAdsInitialized = false;

    private final AtomicBoolean initializationStarted =
            new AtomicBoolean(false);
    private final ExecutorService databaseExecutor =
            Executors.newSingleThreadExecutor(r -> {
                Thread thread = new Thread(r, "DatabaseExecutor");
                thread.setPriority(Thread.NORM_PRIORITY);
                return thread;
            });
    private final List<OnMobileAdsInitializedListener> adsListeners =
            new CopyOnWriteArrayList<>();

    private final List<InitializationListener> initializationListeners =
            new CopyOnWriteArrayList<>();


    // ---------------------------------------------------------
    // Singleton
    // ---------------------------------------------------------
    public static MyApp getInstance() {
        return instance;
    }

    // ---------------------------------------------------------
    // Application onCreate
    // ---------------------------------------------------------
    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        // Firebase
        try {
            FirebaseApp.initializeApp(this);
            FirebaseCrashlytics.getInstance()
                    .setCrashlyticsCollectionEnabled(true);
        } catch (Exception e) {
            Log.e(TAG, "Firebase initialization error", e);
        }
        // Activity lifecycle
        registerActivityLifecycleCallbacks(this);

        // App Open Manager
        appOpenAdManager = new AppOpenAdManager(this);

        // Application lifecycle
        ProcessLifecycleOwner
                .get()
                .getLifecycle()
                .addObserver(this);

        Log.d(TAG, "MyApp created");
    }

    // ---------------------------------------------------------
    // Interfaces
    // ---------------------------------------------------------
    public interface OnMobileAdsInitializedListener {
        void onAdsInitialized();
    }

    public interface InitializationListener {
        void onMobileAdsInitialized();
    }

    // ---------------------------------------------------------
    // Add listeners
    // ---------------------------------------------------------
    public void addAdsInitializationListener(
            @NonNull OnMobileAdsInitializedListener listener) {
        if (mobileAdsInitialized) {
            listener.onAdsInitialized();
            return;
        }
        adsListeners.add(listener);
    }

    public void addInitializationListener(
            @NonNull InitializationListener listener) {
        if (mobileAdsInitialized) {
            listener.onMobileAdsInitialized();
            return;
        }
        initializationListeners.add(listener);
    }

    public static void removeInitializationListener(
            @NonNull InitializationListener listener) {
        if (instance != null) {
            instance.initializationListeners.remove(listener);
        }
    }

    // ---------------------------------------------------------
    // Request UMP Consent
    // ---------------------------------------------------------
    private void requestConsentInformation(
            @NonNull Activity activity) {
        Log.d(TAG, "Requesting UMP consent information");
        consentInformation = UserMessagingPlatform.getConsentInformation(this);
        ConsentRequestParameters params = new ConsentRequestParameters.Builder().build();
        consentInformation.requestConsentInfoUpdate(
                activity,
                params,
                () -> {
                    consentInfoReady = true;
                    Log.d(TAG,"UMP consent information updated");
                    showConsentFormIfRequired();
                },
                // ERROR
                error -> {
                    Log.e(
                            TAG,
                            "UMP consent update failed: "
                                    + error.getMessage()
                    );
                    /*
                     * UMP may still have a valid consent
                     * state from the previous session.
                     *
                     * Check canRequestAds().
                     */
                    initializeMobileAdsSdkIfPossible();
                }
        );
    }


    // ---------------------------------------------------------
    // Show Consent Form
    // ---------------------------------------------------------

    private void showConsentFormIfRequired() {
        if (!consentInfoReady) {
            Log.d(TAG,"Consent information not ready");
            return;
        }

        if (consentFormHandled) {
            return;
        }

        Activity activity = getCurrentActivity();
        if (activity == null) {
            Log.d(TAG,"No current Activity available");
            return;
        }
        consentFormHandled = true;

        Log.d(TAG,"Loading/showing UMP consent form");
        UserMessagingPlatform
                .loadAndShowConsentFormIfRequired(
                        activity,
                        formError -> {
                            if (formError != null) {
                                Log.e(TAG,"Consent form error: "+ formError.getMessage()
                                );
                            }
                            /*
                             * Consent process is complete.
                             */
                            initializeMobileAdsSdkIfPossible();
                        }
                );
    }


    // ---------------------------------------------------------
    // Initialize Mobile Ads
    // ---------------------------------------------------------

    private void initializeMobileAdsSdkIfPossible() {
        if (mobileAdsInitialized) {
            return;
        }

        if (!consentInfoReady) {
            Log.d(TAG,"Waiting for UMP consent information");
            return;
        }

        if (consentInformation == null) {
            Log.e(TAG,"ConsentInformation is null");
            return;
        }

        if (!consentInformation.canRequestAds()) {
            Log.w(TAG,"Ads cannot be requested because consent "+ "has not been obtained");
            return;
        }


        /*
         * Prevent duplicate initialization.
         */
        if (!initializationStarted.compareAndSet(false,true)) {
            Log.d(TAG,"Mobile Ads initialization already started");
            return;
        }

        Log.d(TAG,"Starting Mobile Ads initialization");

        /*
         * GMA Next-Gen initialization should happen
         * on a background thread.
         */
        new Thread(() -> {
            try {
                MobileAds.initialize(MyApp.this,new InitializationConfig.Builder(ADMOB_APP_ID).build(),
                        initializationStatus -> {
                            /*
                             * Callback is called after adapter
                             * initialization is complete.
                             */
                            runOnMainThread(() -> {
                                mobileAdsInitialized = true;
                                Log.d(
                                        TAG,
                                        "Mobile Ads initialized"
                                );
                                /*
                                 * Initialize your custom
                                 * interstitial manager.
                                 */
                                InterstitialAdManager
                                        .getInstance()
                                        .initialize(
                                                MyApp.this,
                                                FmConstants.INTERSTITIAL_AD_CODE
                                        );

                                // Load Interstitial
                                InterstitialAdManager
                                        .getInstance()
                                        .loadIfNeeded();

                                // Load App Open
                                appOpenAdManager.loadIfNeeded();

                                // Notify listeners
                                notifyAdsInitialized();
                            });
                        });
            } catch (Exception e) {
                Log.e(
                        TAG,
                        "Mobile Ads initialization failed",
                        e
                );
                /*
                 * Allow retry if initialization itself failed.
                 */
                initializationStarted.set(false);
            }
        }).start();
    }


    // ---------------------------------------------------------
    // Notify listeners
    // ---------------------------------------------------------

    private void notifyAdsInitialized() {
        /*
         * Notify normal listeners.
         */
        for (OnMobileAdsInitializedListener listener: adsListeners) {
            try {
                listener.onAdsInitialized();
            } catch (Exception e) {
                Log.e(
                        TAG,
                        "Ads initialization listener failed",
                        e
                );
            }
        }
        adsListeners.clear();

        /*
         * Notify initialization listeners.
         */
        for (InitializationListener listener: initializationListeners) {
            try {
                listener.onMobileAdsInitialized();
            } catch (Exception e) {
                Log.e(
                        TAG,
                        "Initialization listener failed",
                        e
                );
            }
        }
        initializationListeners.clear();
    }


    // ---------------------------------------------------------
    // Application Lifecycle
    // ---------------------------------------------------------

    @Override
    public void onStart( @NonNull LifecycleOwner owner) {
        Activity activity = getCurrentActivity();
        if (activity == null) {
            return;
        }
        Log.d(TAG,"Application moved to foreground");
        /*
         * Make sure UMP is ready.
         */
        if (consentInformation == null) {
            requestConsentInformation(activity);
            return;
        }

        /*
         * If consent information has not been
         * requested yet.
         */
        if (!consentInfoReady) {
            requestConsentInformation(activity);
            return;
        }

        /*
         * Show consent form if needed.
         */
        showConsentFormIfRequired();

        /*
         * Don't load/show ads before Mobile Ads
         * initialization.
         */
        if (!mobileAdsInitialized) {
            return;
        }


        /*
         * Load App Open ad if necessary.
         */
        /*if (!appOpenAdManager.isLoadingAd() && !appOpenAdManager.isAdAvailable()) {
            Log.d(TAG,"App Open ad unavailable - loading");
             appOpenAdManager.loadAd();
        }*/

        if (!appOpenAdManager.isAdAvailable()) {
            appOpenAdManager.loadIfNeeded();
        } else {
            appOpenAdManager.showAdIfAvailable(activity);
        }


        /*
         * Load interstitial if necessary.
         */
        InterstitialAdManager interstitialManager =InterstitialAdManager.getInstance();
        interstitialManager.loadIfNeeded();
    }


    // ---------------------------------------------------------
    // Activity Lifecycle
    // ---------------------------------------------------------

    @Override
    public void onActivityCreated(@NonNull Activity activity,@Nullable Bundle savedInstanceState) {
    }


    @Override
    public void onActivityStarted(
            @NonNull Activity activity) {
        currentActivity = activity;
        currentActivityRef =
                new WeakReference<>(activity);
        /*
         * First Activity of the app.
         */
        if (!consentInfoReady) {
            requestConsentInformation(activity);
        } else {
            showConsentFormIfRequired();
        }
    }


    @Override
    public void onActivityResumed(
            @NonNull Activity activity) {
        currentActivity = activity;
        currentActivityRef =
                new WeakReference<>(activity);

        /*
         * If consent wasn't processed yet,
         * try again with the current Activity.
         */
        if (!consentInfoReady) {
            requestConsentInformation(activity);
        } else {
            showConsentFormIfRequired();
        }
    }


    @Override
    public void onActivityPaused(
            @NonNull Activity activity) {
    }


    @Override
    public void onActivityStopped(
            @NonNull Activity activity) {
        /*
         * Don't immediately clear currentActivity
         * if another Activity has already become active.
         */
        if (currentActivity == activity) {
            currentActivity = null;
        }
    }


    @Override
    public void onActivitySaveInstanceState(
            @NonNull Activity activity,
            @NonNull Bundle outState) {
    }


    @Override
    public void onActivityDestroyed(
            @NonNull Activity activity) {
        if (currentActivityRef != null && currentActivityRef.get() == activity) {
            currentActivityRef.clear();
            currentActivityRef = null;
        }
        if (currentActivity == activity) {
            currentActivity = null;
        }
    }


    // ---------------------------------------------------------
    // Get Current Activity
    // ---------------------------------------------------------

    private Activity getCurrentActivity() {
        if (currentActivityRef == null) {
            return null;
        }

        Activity activity = currentActivityRef.get();

        if (activity == null
                || activity.isFinishing()
                || activity.isDestroyed()) {

            return null;
        }

        return activity;
    }


    // ---------------------------------------------------------
    // Main Thread Helper
    // ---------------------------------------------------------

    private void runOnMainThread(@NonNull Runnable runnable) {
        new Handler(Looper.getMainLooper()).post(runnable);
    }


    // ---------------------------------------------------------
    // Request Queue
    // ---------------------------------------------------------

    public RequestQueue getRequestQueue() {
        if (requestQueue == null) {
            requestQueue = Volley.newRequestQueue(getApplicationContext());
        }
        return requestQueue;
    }


    public <T> void addToRequestQueue(
            Request<T> request) {
        getRequestQueue().add(request);
    }


    // ---------------------------------------------------------
    // Status
    // ---------------------------------------------------------
    public boolean isInitialized() {
        return mobileAdsInitialized;
    }

    public ExecutorService getDatabaseExecutor() {
        return databaseExecutor;
    }
}

