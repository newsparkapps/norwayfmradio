package com.newsparkapps.norwayfmradio.util;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.newsparkapps.norwayfmradio.R;
import com.newsparkapps.norwayfmradio.models.RadioStation;

import java.io.InputStreamReader;
import java.io.Reader;
import java.util.List;

public class ShoutcastHelper {

    public static List<RadioStation> retrieveShoutcasts(Context context) {
        Reader reader = new InputStreamReader(context.getResources().openRawResource(R.raw.norway));
        return (new Gson()).fromJson(reader, new TypeToken<List<Shoutcast>>() {
        }.getType());
    }

}
