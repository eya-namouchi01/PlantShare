package com.example.plantshare.ui.publish;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.plantshare.R;
import com.example.plantshare.util.VoicePlayer;
import com.google.android.material.button.MaterialButton;

import java.io.File;

/**
 * Records an optional voice note (AAC, mono, 60 s maximum) and lets the author
 * listen to it or delete it before publishing.
 */
public class VoiceNoteFragment extends Fragment {

    public static final int MAX_DURATION_SEC = 60;

    private static final String TAG = "VoiceNoteFragment";
    private static final String STATE_FILE = "voice_file";
    private static final String STATE_DURATION = "voice_duration";
    /** About 240 KB per minute, i.e. about 320 KB once encoded in Base64. */
    private static final int BIT_RATE = 32_000;
    private static final int SAMPLE_RATE = 22_050;
    private static final int MIN_DURATION_MS = 1_000;
    private static final long TIMER_INTERVAL_MS = 250;

    private TextView statusText;
    private MaterialButton recordButton;
    private MaterialButton playButton;
    private MaterialButton deleteButton;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private VoicePlayer player;
    private MediaRecorder recorder;
    private File recordingFile;
    private long recordingStartedAt;

    @Nullable private File recordedFile;
    private long durationSec;

    private final ActivityResultLauncher<String> microphonePermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startRecording();
                } else {
                    Toast.makeText(requireContext(), R.string.voice_permission_denied, Toast.LENGTH_LONG).show();
                }
            });

    private final Runnable timerUpdater = new Runnable() {
        @Override
        public void run() {
            if (recorder == null) return;
            long elapsedSec = (SystemClock.elapsedRealtime() - recordingStartedAt) / 1000;
            statusText.setText(getString(R.string.voice_recording,
                    VoicePlayer.formatDuration(elapsedSec), VoicePlayer.formatDuration(MAX_DURATION_SEC)));
            handler.postDelayed(this, TIMER_INTERVAL_MS);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_voice_note, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        statusText = view.findViewById(R.id.voice_status);
        recordButton = view.findViewById(R.id.voice_record_button);
        playButton = view.findViewById(R.id.voice_play_button);
        deleteButton = view.findViewById(R.id.voice_delete_button);

        player = new VoicePlayer(new VoicePlayer.Listener() {
            @Override
            public void onPlayingChanged(boolean playing) {
                playButton.setText(playing ? R.string.voice_pause : R.string.voice_play);
                playButton.setIconResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
            }

            @Override
            public void onProgress(int positionMs, int durationMs) {
                // Only the play/pause state is shown while previewing.
            }
        });

        recordButton.setOnClickListener(v -> {
            if (recorder != null) {
                stopRecording();
            } else {
                requestRecording();
            }
        });
        playButton.setOnClickListener(v -> {
            if (recordedFile != null) player.toggle(recordedFile);
        });
        deleteButton.setOnClickListener(v -> deleteRecording());

        if (savedInstanceState != null) {
            String path = savedInstanceState.getString(STATE_FILE);
            if (path != null && new File(path).exists()) {
                recordedFile = new File(path);
                durationSec = savedInstanceState.getLong(STATE_DURATION);
            }
        }
        updateUi();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (recordedFile != null) {
            outState.putString(STATE_FILE, recordedFile.getAbsolutePath());
            outState.putLong(STATE_DURATION, durationSec);
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        if (recorder != null) stopRecording();
        player.pause();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        handler.removeCallbacks(timerUpdater);
        player.release();
    }

    // ---------------------------------------------------------- public API

    public boolean isRecording() {
        return recorder != null;
    }

    /** The recorded file, or null if the author did not record a voice note. */
    @Nullable
    public File getRecordedFile() {
        return recordedFile;
    }

    public long getDurationSec() {
        return durationSec;
    }

    // ----------------------------------------------------------- recording

    private void requestRecording() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            startRecording();
        } else {
            microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    private void startRecording() {
        player.release();
        File directory = new File(requireContext().getCacheDir(), "voice");
        if (!directory.exists() && !directory.mkdirs()) {
            Toast.makeText(requireContext(), R.string.voice_error, Toast.LENGTH_SHORT).show();
            return;
        }
        recordingFile = new File(directory, "note_" + System.currentTimeMillis() + ".m4a");

        recorder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? new MediaRecorder(requireContext())
                : new MediaRecorder();
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioChannels(1);
            recorder.setAudioSamplingRate(SAMPLE_RATE);
            recorder.setAudioEncodingBitRate(BIT_RATE);
            recorder.setMaxDuration(MAX_DURATION_SEC * 1000);
            recorder.setOutputFile(recordingFile.getAbsolutePath());
            recorder.setOnInfoListener((mr, what, extra) -> {
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    stopRecording();
                }
            });
            recorder.prepare();
            recorder.start();
        } catch (Exception e) {
            Log.e(TAG, "Recording failed to start", e);
            releaseRecorder();
            deleteQuietly(recordingFile);
            Toast.makeText(requireContext(), R.string.voice_error, Toast.LENGTH_SHORT).show();
            updateUi();
            return;
        }
        recordingStartedAt = SystemClock.elapsedRealtime();
        handler.post(timerUpdater);
        updateUi();
    }

    private void stopRecording() {
        if (recorder == null) return;
        handler.removeCallbacks(timerUpdater);
        long elapsedMs = SystemClock.elapsedRealtime() - recordingStartedAt;
        boolean saved = true;
        try {
            recorder.stop();
        } catch (RuntimeException e) {
            // Thrown when no audio data was captured.
            Log.w(TAG, "Recording stopped without data", e);
            saved = false;
        }
        releaseRecorder();

        if (!saved || elapsedMs < MIN_DURATION_MS) {
            deleteQuietly(recordingFile);
            Toast.makeText(requireContext(), R.string.voice_too_short, Toast.LENGTH_SHORT).show();
        } else {
            deleteQuietly(recordedFile);
            recordedFile = recordingFile;
            durationSec = Math.min(MAX_DURATION_SEC, Math.max(1, Math.round(elapsedMs / 1000.0)));
        }
        recordingFile = null;
        updateUi();
    }

    private void deleteRecording() {
        player.release();
        deleteQuietly(recordedFile);
        recordedFile = null;
        durationSec = 0;
        updateUi();
    }

    private void releaseRecorder() {
        if (recorder != null) {
            recorder.release();
            recorder = null;
        }
    }

    private void updateUi() {
        boolean recording = recorder != null;
        boolean hasNote = recordedFile != null;

        recordButton.setText(recording ? R.string.voice_stop
                : hasNote ? R.string.voice_record_again : R.string.voice_record);
        recordButton.setIconResource(recording ? R.drawable.ic_square : R.drawable.ic_mic);
        playButton.setVisibility(hasNote && !recording ? View.VISIBLE : View.GONE);
        deleteButton.setVisibility(hasNote && !recording ? View.VISIBLE : View.GONE);

        if (!recording) {
            statusText.setText(hasNote
                    ? getString(R.string.voice_recorded, VoicePlayer.formatDuration(durationSec))
                    : getString(R.string.voice_none));
        }
    }

    private static void deleteQuietly(@Nullable File file) {
        if (file != null && file.exists() && !file.delete()) {
            Log.w(TAG, "Could not delete " + file);
        }
    }
}
