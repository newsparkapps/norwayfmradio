package com.newsparkapps.norwayfmradio.activities;

import static android.view.View.GONE;
import static com.newsparkapps.norwayfmradio.FmConstants.BANNER_AD_CODE;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.bumptech.glide.Glide;
import com.google.android.libraries.ads.mobile.sdk.banner.AdSize;
import com.google.android.libraries.ads.mobile.sdk.banner.AdView;
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAd;
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdRefreshCallback;
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdRequest;
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback;
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError;
import com.newsparkapps.norwayfmradio.MyApp;
import com.newsparkapps.norwayfmradio.R;
import com.newsparkapps.norwayfmradio.UserActionTracker;
import com.newsparkapps.norwayfmradio.Utils;
import com.newsparkapps.norwayfmradio.fragments.HomeFragment;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Random;


public class Home extends AppCompatActivity {
    private static final String TAG = "Home";
    private Toolbar toolbar;
    private AdView bannerAdView;
    private boolean houseAdFallbackRequested = false;
    CardView houseads;
    TextView adName, adCategory,adButton;
    ImageView adImage;

    private boolean bannerLoaded = false;
    private boolean initialRetryAttempted = false;
    private FrameLayout adContainer;
    private MyApp.InitializationListener adsInitializationListener;
    private JSONArray houseAdsArray;
    private final Random random = new Random();
    private int lastHouseAdIndex = -1;

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.home);

        View rootView = findViewById(R.id.root_view);
        Utils.enableEdgeToEdge(this, rootView);

        toolbar = findViewById(R.id.toolbar);
        adContainer = findViewById(R.id.ad_view_container);
        houseads = findViewById(R.id.houseads);
        adName = findViewById(R.id.adName);
        adCategory = findViewById(R.id.adCategory);
        adButton = findViewById(R.id.adButton);
        adImage = findViewById(R.id.adImage);

        adContainer.setVisibility(View.GONE);
        houseads.setVisibility(View.GONE);

        setSupportActionBar(toolbar);

        toolbar.setNavigationOnClickListener(v ->
                getOnBackPressedDispatcher().onBackPressed()
        );

        if (savedInstanceState == null) {
            loadFragment(new HomeFragment(),false);
        }
        UserActionTracker.increase(this);
        // Load banner after Mobile Ads initialization
        initializeHouseAds();
        setupAds();
    }


    // =========================================================
    // ADS
    // =========================================================
    private void setupAds() {
        MyApp myApp = MyApp.getInstance();
        if (myApp == null) {
            Log.e(TAG, "MyApp instance is null");
            return;
        }
        /*
         * Mobile Ads already initialized.
         */
        if (myApp.isInitialized()) {
            Log.d(TAG, "Mobile Ads already initialized");
            createAndLoadBanner();
            return;
        }
        /*
         * Mobile Ads initialization is still in progress.
         * Wait for callback instead of checking every second.
         */
        Log.d(TAG, "Waiting for Mobile Ads initialization");
        adsInitializationListener = () -> {
            Log.d(TAG, "Mobile Ads initialization callback");
            if (isFinishing() || isDestroyed()) {
                return;
            }
            runOnUiThread(this::createAndLoadBanner);
        };
        myApp.addInitializationListener(
                adsInitializationListener
        );
    }

    // =========================================================
    // CREATE BANNER
    // =========================================================
    private void createAndLoadBanner() {
        Log.d(TAG, "createAndLoadBanner");
        if (bannerAdView != null) {
            Log.d(TAG, "Banner already created");
            return;
        }
        /*
         * Extra Activity safety check.
         */
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Log.d(TAG, "Creating banner");
        bannerAdView = new AdView(this);
        loadBannerAd(bannerAdView);
    }


    // =========================================================
    // LOAD BANNER
    // =========================================================

    private void loadBannerAd(@NonNull AdView adView) {

        AdSize adSize = AdSize.getInlineAdaptiveBannerAdSize(360,60);

        BannerAdRequest adRequest =
                new BannerAdRequest.Builder(BANNER_AD_CODE, adSize)
                        .build();

        Log.d(TAG, "Requesting banner");

        adView.loadAd(
                adRequest,
                new AdLoadCallback<BannerAd>() {

                    @Override
                    public void onAdLoaded(@NonNull BannerAd bannerAd) {

                        Log.d(TAG, "Banner loaded");

                        mainHandler.post(() -> {

                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            if (bannerAdView.getParent() == null) {
                                adContainer.addView(bannerAdView);
                            }

                            bannerLoaded = true;
                            hideHouseAdFallback();
                        });

                        bannerAd.setBannerAdRefreshCallback(
                                new BannerAdRefreshCallback() {

                                    @Override
                                    public void onAdRefreshed() {

                                        Log.d(TAG, "Banner refreshed");

                                        mainHandler.post(() -> {

                                            if (isFinishing() || isDestroyed()) {
                                                return;
                                            }

                                            bannerLoaded = true;
                                            hideHouseAdFallback();
                                        });
                                    }

                                    @Override
                                    public void onAdFailedToRefresh(
                                            @NonNull LoadAdError adError) {

                                        Log.e(TAG,
                                                "Banner refresh failed: "
                                                        + adError.getMessage());

                                        mainHandler.post(() -> {

                                            if (isFinishing() || isDestroyed()) {
                                                return;
                                            }

                                            bannerLoaded = false;
                                            showHouseAdFallback();
                                        });
                                    }
                                });
                    }

                    @Override
                    public void onAdFailedToLoad(
                            @NonNull LoadAdError adError) {

                        Log.e(TAG,
                                "Banner failed: "
                                        + adError.getCode()
                                        + " | "
                                        + adError.getMessage());

                        if (!initialRetryAttempted) {

                            initialRetryAttempted = true;
                            retryBannerOnce();

                        } else {

                            mainHandler.post(() -> {

                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }

                                bannerLoaded = false;
                                showHouseAdFallback();
                            });
                        }
                    }
                }
        );
    }


    private void retryBannerOnce() {
        mainHandler.postDelayed(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (bannerAdView == null) {
                return;
            }
            Log.d(TAG, "Retrying banner after initial failure");
            loadBannerAd(bannerAdView);
        }, 5000);
    }

    // =========================================================
    // TOOLBAR
    // =========================================================
    public void setupToolbar(String title,boolean showBackButton) {
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(title);
            getSupportActionBar()
                    .setDisplayHomeAsUpEnabled(
                            showBackButton
                    );
        }
        toolbar.setNavigationOnClickListener(v ->
                getOnBackPressedDispatcher()
                        .onBackPressed()
        );
    }


    // =========================================================
    // FRAGMENTS
    // =========================================================
    public void loadFragment(Fragment fragment,boolean addToBackStack) {
        try {
            FragmentTransaction transaction =
                    getSupportFragmentManager()
                            .beginTransaction()
                            .replace(
                                    R.id.fragmentContainer,
                                    fragment
                            );
            if (addToBackStack
                    && !(fragment instanceof HomeFragment)) {
                transaction.addToBackStack(null);
            }
            transaction.commit();
        } catch (Exception e) {
            Log.e(
                    TAG,
                    "Fragment transaction failed",
                    e
            );
        }
    }


    // =========================================================
    // ACTIVITY LIFECYCLE
    // =========================================================
    @Override
    protected void onResume() {
        super.onResume();
        Log.d(TAG, "Home onResume");
        /*
         * No bannerAdView.resume() needed
         * with GMA Next-Gen.
         */
    }


    @Override
    protected void onPause() {
        Log.d(TAG, "Home onPause");
        /*
         * No bannerAdView.pause() needed
         * with GMA Next-Gen.
         */
        super.onPause();
    }


    @Override
    protected void onDestroy() {
        Log.d(TAG, "Home onDestroy");
        mainHandler.removeCallbacksAndMessages(null);
        if (adsInitializationListener != null) {
            MyApp.removeInitializationListener(
                    adsInitializationListener
            );
            adsInitializationListener = null;
        }
        if (bannerAdView != null) {
            if (bannerAdView.getParent() instanceof ViewGroup) {
                ((ViewGroup) bannerAdView.getParent())
                        .removeView(bannerAdView);
            }
            bannerAdView.destroy();
            bannerAdView = null;
        }
        if (adContainer != null) {
            adContainer.removeAllViews();
        }
        mainHandler.removeCallbacksAndMessages(null);
        MyApp.removeInitializationListener(
                adsInitializationListener
        );

        super.onDestroy();
    }

    private String loadHouseAdsJson() {
        try {
            InputStream inputStream = getAssets().open("apps.json");
            BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));
            StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
            reader.close();
            inputStream.close();
            return builder.toString();
        } catch (Exception e) {
            Log.e("HouseAd", "Error loading house_ads.json", e);
            return null;
        }
    }

    private void loadHouseAd() {

        if (isFinishing() || isDestroyed()) {
            Log.d(TAG, "loadHouseAd ignored - Activity destroyed");
            return;
        }

        if (houseAdsArray == null || houseAdsArray.length() == 0) {
            return;
        }

        try {
            ArrayList<Integer> activeIndexes = new ArrayList<>();

            for (int i = 0; i < houseAdsArray.length(); i++) {
                JSONObject app = houseAdsArray.getJSONObject(i);

                if (app.optBoolean("active", false)) {
                    activeIndexes.add(i);
                }
            }

            if (activeIndexes.isEmpty()) {
                houseads.setVisibility(GONE);
                return;
            }

            ArrayList<Integer> availableIndexes =
                    new ArrayList<>(activeIndexes);

            if (availableIndexes.size() > 1) {
                availableIndexes.remove(
                        Integer.valueOf(lastHouseAdIndex)
                );
            }

            int selectedIndex =
                    availableIndexes.get(
                            random.nextInt(
                                    availableIndexes.size()
                            )
                    );

            lastHouseAdIndex = selectedIndex;

            JSONObject selectedApp =
                    houseAdsArray.getJSONObject(selectedIndex);

            String name = selectedApp.optString("name");
            String category = selectedApp.optString("category");
            String imageUrl = selectedApp.optString("image");
            String url = selectedApp.optString("url");

            adName.setText(name);

            Utils.setFMAnalytics(
                    "ads_" + name,
                    this
            );

            String formattedCategory = category;

            if (!category.isEmpty()) {
                formattedCategory =
                        category.substring(0, 1).toUpperCase()
                                + category.substring(1);
            }

            adCategory.setText(formattedCategory);

            Glide.with(adImage)
                    .load(imageUrl)
                    .placeholder(R.drawable.norway_fm_radio_logo)
                    .error(R.drawable.norway_fm_radio_logo)
                    .into(adImage);

            adButton.setOnClickListener(v -> {

                if (isFinishing() || isDestroyed()) {
                    return;
                }

                try {
                    startActivity(
                            new Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(url)
                            )
                    );

                    Utils.setFMAnalytics(
                            "adsclicked_" + name,
                            this
                    );

                } catch (Exception e) {
                    Log.e(
                            TAG,
                            "Unable to open house ad",
                            e
                    );
                }
            });

        } catch (JSONException e) {
            Log.e(
                    TAG,
                    "House ad JSON error",
                    e
            );
        }
    }


    private void initializeHouseAds() {
        new Thread(() -> {
            String jsonString = loadHouseAdsJson();
            if (jsonString == null) {
                return;
            }
            JSONArray loadedArray;
            try {
                JSONObject root = new JSONObject(jsonString);
                loadedArray = root.getJSONArray("apps");
            } catch (JSONException e) {
                Log.e(TAG, "Invalid house ads JSON", e);
                return;
            }
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                houseAdsArray = loadedArray;
                if (houseAdFallbackRequested) {
                    showHouseAdFallback();
                }
                Log.d(TAG, "House ads loaded: " +
                        houseAdsArray.length());
            });
        }).start();
    }

    private void showHouseAdFallback() {
        houseAdFallbackRequested = true;
        if (houseAdsArray == null || houseAdsArray.length() == 0) {
            return;
        }
        adContainer.setVisibility(View.GONE);
        houseads.setVisibility(View.VISIBLE);
        loadHouseAd();
    }

    private void hideHouseAdFallback() {
        houseAdFallbackRequested = false;
        houseads.setVisibility(View.GONE);
        adContainer.setVisibility(View.VISIBLE);
    }
}