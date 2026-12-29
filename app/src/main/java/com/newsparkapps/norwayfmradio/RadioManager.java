package com.newsparkapps.norwayfmradio;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.newsparkapps.norwayfmradio.models.RadioStation;

import java.util.ArrayList;
import java.util.List;

public class RadioManager {

    private static final String TAG = "RadioManager";

    public static final String ACTION_INIT = "ACTION_INIT";

    private static RadioManager instance;

    private final Context appContext;

    private RadioServices service;

    private boolean isBound = false;
    private boolean bindRequested = false;

    // Pending station while the service is connecting.
    private Station pendingStation;

    // Current station.
    private Station currentStation;

    // Current playback queue.
    private final List<Station> stationQueue = new ArrayList<>();

    // Current station position in the queue.
    private int currentStationIndex = -1;


    // ---------------------------------------------------------
    // SINGLETON
    // ---------------------------------------------------------

    private RadioManager(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static synchronized RadioManager with(Context context) {

        if (instance == null) {
            instance = new RadioManager(context);
        }

        return instance;
    }


    // ---------------------------------------------------------
    // SERVICE CONNECTION
    // ---------------------------------------------------------

    private final ServiceConnection serviceConnection =
            new ServiceConnection() {

                @Override
                public void onServiceConnected(
                        ComponentName name,
                        IBinder binder) {

                    service = ((RadioServices.LocalBinder) binder)
                            .getService();

                    isBound = true;
                    bindRequested = false;

                    Log.d(TAG, "Radio service connected");

                    // Play pending station after service connection.
                    if (pendingStation != null) {

                        Station stationToPlay = pendingStation;

                        pendingStation = null;

                        currentStation = stationToPlay;

                        service.play(stationToPlay);
                    }
                }

                @Override
                public void onServiceDisconnected(ComponentName name) {

                    isBound = false;
                    bindRequested = false;

                    service = null;

                    Log.d(TAG, "Radio service disconnected");
                }

                @Override
                public void onBindingDied(ComponentName name) {

                    isBound = false;
                    bindRequested = false;
                    service = null;

                    Log.w(TAG, "Radio service binding died");
                }

                @Override
                public void onNullBinding(ComponentName name) {

                    isBound = false;
                    bindRequested = false;
                    service = null;

                    Log.e(TAG, "Radio service returned null binding");
                }
            };


    // ---------------------------------------------------------
    // START AND BIND SERVICE
    // ---------------------------------------------------------

    public synchronized void startAndBind() {

        try {

            Intent intent = new Intent(
                    appContext,
                    RadioServices.class
            );

            intent.setAction(RadioServices.ACTION_INIT);

            // Start foreground service.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

                ContextCompat.startForegroundService(
                        appContext,
                        intent
                );

            } else {

                appContext.startService(intent);
            }

            // Avoid duplicate bind requests.
            if (!isBound && !bindRequested) {

                bindRequested = appContext.bindService(
                        intent,
                        serviceConnection,
                        Context.BIND_AUTO_CREATE
                );

                if (!bindRequested) {
                    Log.e(TAG, "Unable to bind radio service");
                }
            }

        } catch (Exception e) {

            Log.e(TAG, "Unable to start radio service", e);

            bindRequested = false;
        }
    }


    // ---------------------------------------------------------
    // UNBIND SERVICE
    // ---------------------------------------------------------

    public synchronized void unbind() {

        if (!isBound) {
            return;
        }

        try {

            appContext.unbindService(serviceConnection);

        } catch (IllegalArgumentException e) {

            Log.w(TAG, "Service was already unbound");

        } finally {

            isBound = false;
            bindRequested = false;
            service = null;
        }
    }


    // ---------------------------------------------------------
    // KILL SERVICE
    // ---------------------------------------------------------

    public void killFMService() {
        if (service != null) {
            service.killFMService();
        } else {
            Log.w(TAG, "Cannot kill service: service not connected");
        }
    }


    // ---------------------------------------------------------
    // PLAY SINGLE STATION
    // ---------------------------------------------------------

    public void play(
            String name,
            String image,
            String url) {

        if (url == null || url.trim().isEmpty()) {
            Log.e(TAG, "Cannot play station: URL is empty");
            return;
        }

        Station station = new Station(
                name,
                image,
                url
        );

        currentStation = station;

        // Update queue position if this station exists in queue.
        updateCurrentQueuePosition(station);

        if (service != null) {

            service.play(station);

        } else {

            pendingStation = station;

            startAndBind();
        }
    }


    // ---------------------------------------------------------
    // SET QUEUE AND PLAY SELECTED STATION
    // ---------------------------------------------------------

    public synchronized void setQueueAndPlay(
            List<RadioStation> stations,
            int selectedPosition) {

        if (stations == null || stations.isEmpty()) {
            Log.w(TAG, "Station queue is empty");
            return;
        }

        if (selectedPosition < 0 ||
                selectedPosition >= stations.size()) {

            Log.w(TAG, "Invalid selected station position");
            return;
        }

        stationQueue.clear();

        int selectedQueueIndex = -1;

        for (int i = 0; i < stations.size(); i++) {

            RadioStation item = stations.get(i);

            if (item == null ||
                    item.getUrl() == null ||
                    item.getUrl().trim().isEmpty()) {

                continue;
            }

            // Preserve the correct index even if duplicate URLs exist.
            if (i == selectedPosition) {
                selectedQueueIndex = stationQueue.size();
            }

            stationQueue.add(
                    new Station(
                            item.getName(),
                            item.getImage(),
                            item.getUrl()
                    )
            );
        }

        if (selectedQueueIndex < 0) {

            Log.w(TAG, "Selected station is not playable");
            return;
        }

        currentStationIndex = selectedQueueIndex;

        playCurrentStation();
    }


    // ---------------------------------------------------------
    // PLAY CURRENT QUEUE STATION
    // ---------------------------------------------------------

    private synchronized void playCurrentStation() {

        if (currentStationIndex < 0 ||
                currentStationIndex >= stationQueue.size()) {

            Log.w(TAG, "Invalid current station index");
            return;
        }

        currentStation = stationQueue.get(currentStationIndex);

        if (service != null) {

            pendingStation = null;

            service.play(currentStation);

        } else {

            pendingStation = currentStation;

            startAndBind();
        }
    }


    // ---------------------------------------------------------
    // NEXT STATION
    // ---------------------------------------------------------

    public synchronized boolean playNextStation() {

        if (stationQueue.isEmpty()) {
            Log.e(TAG, "Cannot play next: station queue is empty");
            return false;
        }

        if (currentStationIndex < 0 ||
                currentStationIndex >= stationQueue.size()) {
            Log.e(TAG, "Invalid station index: " + currentStationIndex);
            return false;
        }

        currentStationIndex =
                (currentStationIndex + 1) % stationQueue.size();

        Log.d(TAG, "Playing next station: "
                + currentStationIndex
                + " / "
                + stationQueue.size());

        playCurrentStation();

        return true;
    }


    // ---------------------------------------------------------
    // PREVIOUS STATION
    // ---------------------------------------------------------

    public synchronized boolean playPreviousStation() {

        if (stationQueue.isEmpty() || currentStationIndex < 0) {

            Log.w(TAG, "Previous station unavailable");
            return false;
        }

        currentStationIndex =
                (currentStationIndex - 1 + stationQueue.size())
                        % stationQueue.size();

        playCurrentStation();

        return true;
    }


    // ---------------------------------------------------------
    // UPDATE QUEUE POSITION
    // ---------------------------------------------------------

    private void updateCurrentQueuePosition(Station station) {

        if (station == null || stationQueue.isEmpty()) {
            return;
        }

        for (int i = 0; i < stationQueue.size(); i++) {

            Station item = stationQueue.get(i);

            if (item.url != null &&
                    item.url.equals(station.url)) {

                currentStationIndex = i;
                return;
            }
        }

        // Station not present in the existing queue.
        currentStationIndex = -1;
    }


    // ---------------------------------------------------------
    // PAUSE
    // ---------------------------------------------------------

    public void pause() {
        if (service != null) {
            FmConstants.isPlaying = false;
            service.pause();
        }
    }


    // ---------------------------------------------------------
    // STOP
    // ---------------------------------------------------------

    public void stop() {

        if (service != null) {
            service.stopPlayback();
        }
    }


    // ---------------------------------------------------------
    // PLAYBACK STATUS
    // ---------------------------------------------------------

    public boolean isPlaying() {

        return service != null && service.isPlaying();
    }


    // ---------------------------------------------------------
    // TOGGLE PLAYBACK
    // ---------------------------------------------------------

    public void toggle() {
        if (service == null) {
            if (pendingStation != null) {
                startAndBind();
            } else {
                Log.w(TAG, "Cannot toggle: service is not connected");
            }
            return;
        }
        service.toggle();
    }


    // ---------------------------------------------------------
    // CURRENT STATION
    // ---------------------------------------------------------

    public synchronized Station getCurrentStation() {

        return currentStation;
    }


    // ---------------------------------------------------------
    // QUEUE INFORMATION
    // ---------------------------------------------------------

    public synchronized int getQueueSize() {

        return stationQueue.size();
    }

    public synchronized int getCurrentStationIndex() {

        return currentStationIndex;
    }

}
