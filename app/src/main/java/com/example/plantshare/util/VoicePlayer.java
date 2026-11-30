package com.example.plantshare.util;

import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.util.Locale;

/** Plays one audio file and reports its progress on the main thread. */
public class VoicePlayer {

    public interface Listener {
        void onPlayingChanged(boolean playing);

        void onProgress(int positionMs, int durationMs);
    }

    private static final String TAG = "VoicePlayer";
    private static final long PROGRESS_INTERVAL_MS = 200;

    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private File currentFile;

    private final Runnable progressUpdater = new Runnable() {
        @Override
        public void run() {
            if (player != null && player.isPlaying()) {
                listener.onProgress(player.getCurrentPosition(), player.getDuration());
                handler.postDelayed(this, PROGRESS_INTERVAL_MS);
            }
        }
    };

    public VoicePlayer(Listener listener) {
        this.listener = listener;
    }

    public boolean isPlaying() {
        return player != null && player.isPlaying();
    }

    /** Starts the file, pauses it if it is playing, or resumes it if it is paused. */
    public void toggle(File file) {
        if (player != null && file.equals(currentFile)) {
            if (player.isPlaying()) {
                pause();
            } else {
                player.start();
                onStarted();
            }
            return;
        }
        release();
        try {
            player = new MediaPlayer();
            player.setDataSource(file.getAbsolutePath());
            player.setOnCompletionListener(mp -> {
                handler.removeCallbacks(progressUpdater);
                listener.onProgress(0, mp.getDuration());
                listener.onPlayingChanged(false);
            });
            player.prepare();
            currentFile = file;
            player.start();
            onStarted();
        } catch (Exception e) {
            Log.e(TAG, "Playback failed", e);
            release();
        }
    }

    public void pause() {
        if (player != null && player.isPlaying()) {
            player.pause();
        }
        handler.removeCallbacks(progressUpdater);
        listener.onPlayingChanged(false);
    }

    /** Frees the MediaPlayer; must be called when the screen is destroyed. */
    public void release() {
        handler.removeCallbacks(progressUpdater);
        if (player != null) {
            player.release();
            player = null;
        }
        currentFile = null;
        listener.onPlayingChanged(false);
    }

    private void onStarted() {
        listener.onPlayingChanged(true);
        handler.post(progressUpdater);
    }

    /** Formats a duration as m:ss, e.g. 0:07 or 1:00. */
    public static String formatDuration(long seconds) {
        return String.format(Locale.FRANCE, "%d:%02d", seconds / 60, seconds % 60);
    }
}
