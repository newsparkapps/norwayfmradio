package com.newsparkapps.norwayfmradio.fragments;

import android.content.Context;
import android.media.AudioManager;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.newsparkapps.norwayfmradio.Circle_image;
import com.newsparkapps.norwayfmradio.PlaybackStatus;
import com.newsparkapps.norwayfmradio.R;
import com.newsparkapps.norwayfmradio.RadioManager;
import com.newsparkapps.norwayfmradio.Station;
import com.newsparkapps.norwayfmradio.StationChangedEvent;
import com.newsparkapps.norwayfmradio.Utils;
import com.newsparkapps.norwayfmradio.activities.Home;
import com.newsparkapps.norwayfmradio.ads.InterstitialAdManager;
import com.newsparkapps.norwayfmradio.db.DatabaseHandler;
import com.newsparkapps.norwayfmradio.models.MyFourites;
import com.newsparkapps.norwayfmradio.models.RadioStation;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.List;

public class PlayerFragment extends BaseFragment {
    private static final String TAG = "PlayerFragment";
    private ImageView favorites;
    private ImageView bgImage;
    private Circle_image stationIcon;
    private ImageButton trigger;
    private ImageButton previousStation;
    private ImageButton nextStation;
    private TextView stationName;
    private SeekBar volumeSeekBar;
    private RadioManager radioManager;
    private DatabaseHandler db;
    private Station currentStation;
    private int navigationClickCount = 0;
    private static final int AD_CLICK_INTERVAL = 3;
    private AudioManager audioManager;

    private boolean favStatus = false;
    private boolean eventBusRegistered = false;

    @Override
    protected String getToolbarTitle() {
        return "Norway Radios";
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {

        View rootView = inflater.inflate(
                R.layout.myplayers,
                container,
                false
        );

        Context appContext =
                requireContext().getApplicationContext();

        radioManager = RadioManager.with(appContext);
        db = DatabaseHandler.getInstance(appContext);

        initializeViews(rootView);
        setupAudioControls();
        setupClickListeners();

        return rootView;
    }

    private void initializeViews(@NonNull View rootView) {
        trigger = rootView.findViewById(R.id.playTrigger);
        favorites = rootView.findViewById(R.id.favorites);
        bgImage = rootView.findViewById(R.id.bgImage);
        stationIcon = rootView.findViewById(R.id.stationimage);
        stationName = rootView.findViewById(R.id.stationame);
        volumeSeekBar = rootView.findViewById(R.id.seekBar);

        // Add these two IDs to myplayers.xml.
        previousStation = rootView.findViewById(R.id.previousStation);
        nextStation = rootView.findViewById(R.id.nextStation);
    }

    // ---------------------------------------------------------------------
    // AUDIO / VOLUME
    // ---------------------------------------------------------------------

    private void setupAudioControls() {
        audioManager = (AudioManager) requireContext()
                .getSystemService(Context.AUDIO_SERVICE);

        requireActivity().setVolumeControlStream(
                AudioManager.STREAM_MUSIC
        );

        if (audioManager == null || volumeSeekBar == null) {
            return;
        }

        volumeSeekBar.setMax(
                audioManager.getStreamMaxVolume(
                        AudioManager.STREAM_MUSIC
                )
        );

        volumeSeekBar.setProgress(
                audioManager.getStreamVolume(
                        AudioManager.STREAM_MUSIC
                )
        );

        volumeSeekBar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {

                    @Override
                    public void onStartTrackingTouch(SeekBar seekBar) {
                        // No action required.
                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar seekBar) {
                        // No action required.
                    }

                    @Override
                    public void onProgressChanged(
                            SeekBar seekBar,
                            int progress,
                            boolean fromUser) {

                        if (fromUser && audioManager != null) {
                            audioManager.setStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    progress,
                                    0
                            );
                        }
                    }
                }
        );
    }

    // ---------------------------------------------------------------------
    // PLAYER CONTROLS
    // ---------------------------------------------------------------------

    private void setupClickListeners() {
        if (trigger != null) {
            trigger.setOnClickListener(v -> togglePlayback());
        }

        if (previousStation != null) {
            previousStation.setOnClickListener(v -> {
                handleNavigationClick(false);
            });
        }

        if (nextStation != null) {
            nextStation.setOnClickListener(v -> {
                handleNavigationClick(true);
            });
        }

        if (favorites != null) {
            favorites.setOnClickListener(v -> toggleFavorite());
        }
    }

    private void togglePlayback() {
        if (radioManager != null) {
            radioManager.toggle();
        }
    }

    private void playNextStation() {
        if (radioManager == null || !radioManager.playNextStation()) {
            showMessage("No next station available");
        }
    }

    private void playPreviousStation() {
        if (radioManager == null || !radioManager.playPreviousStation()) {
            showMessage("No previous station available");
        }
    }

    private void handleNavigationClick(boolean isNext) {

        boolean changed;

        if (isNext) {
            changed = radioManager.playNextStation();
        } else {
            changed = radioManager.playPreviousStation();
        }

        if (!changed) {
            Toast.makeText(requireContext(),
                    "No station available",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        navigationClickCount++;

        if (navigationClickCount >= AD_CLICK_INTERVAL) {
            navigationClickCount = 0;

            InterstitialAdManager.getInstance()
                    .showIfAvailable(requireActivity());
        }
    }

    // ---------------------------------------------------------------------
    // FAVORITES
    // ---------------------------------------------------------------------

    private void toggleFavorite() {
        if (!isAdded() || currentStation == null || db == null) {
            showMessage("No station is currently selected");
            return;
        }

        try {
            if (favStatus) {
                db.deleteMessage(
                        new MyFourites(
                                currentStation.name,
                                currentStation.url,
                                currentStation.image
                        )
                );

                favStatus = false;
                updateFavoriteIcon();

                showMessage("Removed from favorite list");

            } else {
                Utils.setFMAnalytics(
                        "Fav_" + currentStation.name,
                        requireContext()
                );

                db.addShoutcast(
                        new MyFourites(
                                currentStation.name,
                                currentStation.url,
                                currentStation.image
                        )
                );

                favStatus = true;
                updateFavoriteIcon();

                showMessage("Added to favorite list");
            }

        } catch (Exception e) {
            Log.e(TAG, "Unable to update favorite station", e);
            showMessage("Unable to update favorites");
        }
    }

    private boolean isFavoriteNameMatching(String searchTerm) {
        if (searchTerm == null ||
                searchTerm.trim().isEmpty() ||
                db == null) {
            return false;
        }

        List<RadioStation> myFavorites = db.getAllFourites();

        if (myFavorites == null || myFavorites.isEmpty()) {
            return false;
        }

        for (RadioStation item : myFavorites) {
            if (item == null || item.getName() == null) {
                continue;
            }

            if (item.getName().equalsIgnoreCase(searchTerm.trim())) {
                return true;
            }
        }

        return false;
    }

    private void updateFavoriteIcon() {
        if (favorites == null) {
            return;
        }
        favorites.setImageResource(favStatus
                        ? R.drawable.ic_favorites_active
                        : R.drawable.ic_favorites);
    }

    // ---------------------------------------------------------------------
    // EVENT BUS
    // ---------------------------------------------------------------------

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEvent(String status) {
        if (!PlaybackStatus.ERROR.equals(status) || !isAdded()) {
            return;
        }

        showMessage("Station not available");
    }

    @Subscribe(
            sticky = true,
            threadMode = ThreadMode.MAIN
    )
    public void onStationChanged(StationChangedEvent event) {
        if (event == null || event.station == null) {
            return;
        }

        // The sticky event can arrive while the Fragment is not visible.
        if (!isAdded() || getView() == null) {
            return;
        }

        currentStation = event.station;

        Log.d(TAG, "Station changed: " + currentStation.name);

        if (stationName != null) {
            stationName.setText(currentStation.name);
        }

        loadStationImage(currentStation.image);

        if (bgImage != null) {
            bgImage.setImageResource(R.drawable.norway_fm_radio_logo);
        }

        if (trigger != null) {
            trigger.setImageResource(
                    event.isPlaying
                            ? R.drawable.ic_pause
                            : R.drawable.ic_play
            );
        }

        favStatus = isFavoriteNameMatching(currentStation.name);
        updateFavoriteIcon();
    }

    private void loadStationImage(String imageUrl) {
        if (!isAdded() || stationIcon == null) {
            return;
        }

        Glide.with(this)
                .load(imageUrl)
                .placeholder(R.drawable.norway_fm_radio_logo)
                .error(R.drawable.norway_fm_radio_logo)
                .fallback(R.drawable.norway_fm_radio_logo)
                .centerCrop()
                .into(stationIcon);
    }

    // ---------------------------------------------------------------------
    // LIFECYCLE
    // ---------------------------------------------------------------------

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);

        requireActivity()
                .getOnBackPressedDispatcher()
                .addCallback(
                        getViewLifecycleOwner(),
                        new OnBackPressedCallback(true) {
                            @Override
                            public void handleOnBackPressed() {
                                if (!isAdded()) {
                                    return;
                                }

                                Home activity = (Home) requireActivity();

                                activity.getSupportFragmentManager()
                                        .popBackStack();

                                InterstitialAdManager
                                        .getInstance()
                                        .showIfAvailable(activity);
                            }
                        }
                );
    }

    @Override
    public void onStart() {
        super.onStart();

        if (!EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().register(this);
            eventBusRegistered = true;
        }

        if (radioManager != null) {
            radioManager.startAndBind();
        }
    }

    @Override
    public void onStop() {
        if (eventBusRegistered &&
                EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().unregister(this);
            eventBusRegistered = false;
        }

        if (radioManager != null) {
            radioManager.unbind();
        }

        super.onStop();
    }

    @Override
    public void onDestroyView() {
        if (volumeSeekBar != null) {
            volumeSeekBar.setOnSeekBarChangeListener(null);
        }

        if (trigger != null) trigger.setOnClickListener(null);
        if (previousStation != null) previousStation.setOnClickListener(null);
        if (nextStation != null) nextStation.setOnClickListener(null);
        if (favorites != null) favorites.setOnClickListener(null);

        trigger = null;
        previousStation = null;
        nextStation = null;
        favorites = null;
        bgImage = null;
        stationIcon = null;
        stationName = null;
        volumeSeekBar = null;

        super.onDestroyView();
    }

    private void showMessage(String message) {
        if (!isAdded()) {
            return;
        }

        Toast.makeText(
                requireContext(),
                message,
                Toast.LENGTH_SHORT
        ).show();
    }

    @Override
    protected boolean showBackButton() {
        return true;
    }
}
