package com.newsparkapps.norwayfmradio;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.android.play.core.review.ReviewInfo;
import com.google.android.play.core.review.ReviewManagerFactory;

public class ReviewManager {

    public static final String TAG = "ReviewManager";
    private static final String PREF = "review_pref";
    private static final String KEY_LAUNCH_COUNT = "launch_count";
    private static final String KEY_REVIEW_SHOWN = "review_shown";

    public static void checkAndLaunchReview(Activity activity) {
        SharedPreferences pref = activity.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        boolean alreadyShown = pref.getBoolean(KEY_REVIEW_SHOWN, false);
        Log.i(TAG,"alreadyShown "+alreadyShown);
        if (alreadyShown) {
            return;
        }
        pref.edit().putInt(KEY_LAUNCH_COUNT, 0).apply();
        requestReview(activity, pref);
    }

    private static void requestReview(Activity activity,
                                      SharedPreferences pref) {
        Log.i(TAG, "requestReview");
        com.google.android.play.core.review.ReviewManager manager = ReviewManagerFactory.create(activity);
        Task<ReviewInfo> request = manager.requestReviewFlow();
        request.addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                ReviewInfo reviewInfo = task.getResult();
                Task<Void> flow = manager.launchReviewFlow(activity, reviewInfo);
                flow.addOnCompleteListener(task1 -> {
                    if (task1.isSuccessful()) {
                        pref.edit()
                                .putBoolean(KEY_REVIEW_SHOWN, true)
                                .apply();
                        Log.i(TAG, "Review flow completed (likely shown)");
                        Utils.setFMAnalytics("InApp_Review_dialog", activity);
                    } else {
                        Log.e(TAG, "Review flow failed");
                    }
                });
            } else {
                Log.e(TAG, "Review request failed");
            }
        });
    }
}