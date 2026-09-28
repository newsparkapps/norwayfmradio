package com.newsparkapps.norwayfmradio;

import android.content.Context;
import android.content.SharedPreferences;

public class UserActionTracker {

    private static final String PREF = "action_pref";
    private static final String KEY_COUNT = "action_count";

    public static void increase(Context context) {
        SharedPreferences pref = context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        int count = pref.getInt(KEY_COUNT, 0);
        pref.edit()
                .putInt(KEY_COUNT, count + 1)
                .apply();
    }

    public static int launchCount(Context context) {
        SharedPreferences pref =
                context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        return pref.getInt(KEY_COUNT, 0);
    }

}
