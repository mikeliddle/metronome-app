package fyi.mllab.metronome;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class TunerScreen extends ToolScreen {
    private static final String RECORD_AUDIO = Manifest.permission.RECORD_AUDIO;
    private static final int REQUEST_MICROPHONE = 41;
    private static final int SAMPLE_RATE = 44_100;
    private static final String TAG = "Tuner";
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean captureRunning;
    private AudioRecord audioRecord;
    private Thread captureThread;
    private volatile long captureGeneration;
    private Button listenButton;
    private TextView noteLabel;
    private TextView referenceLabel;
    private TextView stateLabel;
    private PitchHistoryView historyGraph;
    private boolean permissionDenied;
    private float smoothedFrequency = Float.NaN;

    TunerScreen(MainActivity host, Bundle state) {
        super(host);
        permissionDenied = state != null && state.getBoolean("microphone_denied");
        buildScreen();
        updateIdleState();
    }

    private void buildScreen() {
        LinearLayout shell = column();
        shell.setPadding(dp(16), 0, dp(16), 0);
        addView(host.screenHeader(R.string.tuner_title, null),
                new LinearLayout.LayoutParams(MATCH, dp(64)));

        LinearLayout readout = column();
        readout.setGravity(Gravity.CENTER_HORIZONTAL);
        shell.addView(readout, new LinearLayout.LayoutParams(MATCH, 0, 1));

        noteLabel = label(R.string.tuner_note_placeholder, 52, INK, "sans-serif-medium");
        noteLabel.setGravity(Gravity.CENTER);
        noteLabel.setMaxLines(1);
        noteLabel.setAutoSizeTextTypeUniformWithConfiguration(32, 52, 2, TypedValue.COMPLEX_UNIT_SP);
        readout.addView(noteLabel, new LinearLayout.LayoutParams(MATCH, WRAP));

        referenceLabel = label(R.string.tuner_reference, 16, MUTED, "sans-serif");
        referenceLabel.setGravity(Gravity.CENTER);
        readout.addView(referenceLabel, new LinearLayout.LayoutParams(MATCH, WRAP));

        historyGraph = new PitchHistoryView(host);
        LinearLayout.LayoutParams graphParams = new LinearLayout.LayoutParams(MATCH, 0, 1);
        graphParams.topMargin = dp(8);
        readout.addView(historyGraph, graphParams);

        listenButton = button(R.string.tuner_start, CANVAS, PEACH, 14);
        listenButton.setOnClickListener(view -> onListenPressed());
        LinearLayout.LayoutParams listenParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        listenParams.gravity = Gravity.CENTER_HORIZONTAL;
        listenParams.topMargin = dp(8);
        shell.addView(listenButton, listenParams);

        stateLabel = label(R.string.tuner_ready, 14, MUTED, "sans-serif");
        stateLabel.setGravity(Gravity.CENTER);
        stateLabel.setPadding(dp(16), dp(12), dp(16), dp(4));
        shell.addView(stateLabel, new LinearLayout.LayoutParams(MATCH, WRAP));

        var privacy = label(R.string.tuner_privacy, 12, MUTED, "sans-serif");
        privacy.setGravity(Gravity.CENTER);
        privacy.setPadding(dp(20), dp(4), dp(20), dp(12));
        shell.addView(privacy, new LinearLayout.LayoutParams(MATCH, WRAP));

        addView(shell, new LinearLayout.LayoutParams(MATCH, 0, 1));
    }

    private void onListenPressed() {
        if (captureRunning) {
            stopListening(false);
            return;
        }
        if (hasMicrophonePermission()) {
            startListening();
        } else if (permissionDenied && !host.shouldShowRequestPermissionRationale(RECORD_AUDIO)) {
            Intent settings = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + host.getPackageName()));
            host.startActivity(settings);
        } else {
            stateLabel.setText(R.string.tuner_permission_wait);
            host.requestPermissions(new String[]{RECORD_AUDIO}, REQUEST_MICROPHONE);
        }
    }

    private boolean hasMicrophonePermission() {
        return host.checkSelfPermission(RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    void onRequestPermissionsResult(int requestCode, int[] grantResults) {
        if (requestCode != REQUEST_MICROPHONE) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            permissionDenied = false;
            startListening();
        } else {
            permissionDenied = true;
            updateIdleState();
        }
    }

    private void updateIdleState() {
        if (captureRunning) return;
        resetPitch();
        if (hasMicrophonePermission()) {
            listenButton.setText(R.string.tuner_start);
            stateLabel.setText(R.string.tuner_ready);
        } else {
            listenButton.setText(isPermanentlyDenied()
                    ? R.string.tuner_open_settings : R.string.tuner_permission_retry);
            stateLabel.setText(permissionDenied
                    ? R.string.tuner_permission_denied : R.string.tuner_permission_required);
        }
    }

    private boolean isPermanentlyDenied() {
        return permissionDenied && !host.shouldShowRequestPermissionRationale(RECORD_AUDIO);
    }

    private void startListening() {
        if (captureRunning || !hasMicrophonePermission()) return;
        int minimumBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minimumBuffer <= 0) {
            showAudioError(null);
            return;
        }

        AudioRecord recorder = null;
        try {
            int bufferSize = Math.max(minimumBuffer, PitchDetector.WINDOW_SIZE * Short.BYTES);
            recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize);
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                recorder.release();
                showAudioError(null);
                return;
            }
            recorder.startRecording();
        } catch (IllegalArgumentException | IllegalStateException | SecurityException error) {
            if (recorder != null) recorder.release();
            showAudioError(error);
            return;
        }

        AudioRecord activeRecorder = recorder;
        audioRecord = recorder;
        long generation = ++captureGeneration;
        captureRunning = true;
        smoothedFrequency = Float.NaN;
        historyGraph.clearHistory();
        listenButton.setText(R.string.tuner_stop);
        stateLabel.setText(R.string.tuner_listening);
        captureThread = new Thread(() -> readMicrophone(activeRecorder, generation), "tuner-audio-capture");
        captureThread.start();
    }

    private void showAudioError(RuntimeException error) {
        if (error != null) android.util.Log.e(TAG, "Could not start microphone capture", error);
        listenButton.setText(R.string.tuner_start);
        stateLabel.setText(R.string.tuner_audio_error);
        resetPitch();
    }

    private void readMicrophone(AudioRecord recorder, long generation) {
        short[] samples = new short[PitchDetector.WINDOW_SIZE];
        while (isCaptureActive(generation)) {
            int count;
            try {
                count = recorder.read(samples, 0, samples.length, AudioRecord.READ_BLOCKING);
            } catch (IllegalStateException error) {
                mainHandler.post(() -> handleReadFailure(error, generation));
                return;
            }
            if (count > 0) {
                float frequency = PitchDetector.estimateFrequency(samples, count, SAMPLE_RATE);
                mainHandler.post(() -> {
                    if (isCaptureActive(generation)) updatePitch(frequency);
                });
            } else if (count < 0) {
                mainHandler.post(() -> handleReadFailure(count, generation));
                return;
            }
        }
    }

    private boolean isCaptureActive(long generation) {
        return captureRunning && captureGeneration == generation;
    }

    private void handleReadFailure(int errorCode, long generation) {
        if (!isCaptureActive(generation)) return;
        android.util.Log.e(TAG, "AudioRecord.read failed: " + errorCode);
        stopAfterReadFailure();
    }

    private void handleReadFailure(IllegalStateException error, long generation) {
        if (!isCaptureActive(generation)) return;
        android.util.Log.e(TAG, "AudioRecord.read failed", error);
        stopAfterReadFailure();
    }

    private void stopAfterReadFailure() {
        stopListening(false);
        stateLabel.setText(R.string.tuner_audio_error);
    }

    private void updatePitch(float frequency) {
        if (!Float.isFinite(frequency)) {
            smoothedFrequency = Float.NaN;
            noteLabel.setText(R.string.tuner_note_placeholder);
            historyGraph.addGap(android.os.SystemClock.uptimeMillis());
            return;
        }
        if (Float.isFinite(smoothedFrequency)
                && Math.abs(1200 * Math.log(frequency / smoothedFrequency) / Math.log(2)) < 100) {
            smoothedFrequency = smoothedFrequency * 0.65f + frequency * 0.35f;
        } else {
            smoothedFrequency = frequency;
        }

        PitchDetector.Note note = PitchDetector.noteForFrequency(smoothedFrequency);
        noteLabel.setText(note.label);
        historyGraph.addPitch(android.os.SystemClock.uptimeMillis(), note.cents);
    }

    private void resetPitch() {
        noteLabel.setText(R.string.tuner_note_placeholder);
    }

    private void stopListening(boolean leavingScreen) {
        boolean wasRunning = captureRunning;
        captureRunning = false;
        if (wasRunning) captureGeneration++;
        AudioRecord recorder = audioRecord;
        audioRecord = null;
        Thread worker = captureThread;
        captureThread = null;

        if (recorder != null) {
            try {
                recorder.stop();
            } catch (IllegalStateException error) {
                android.util.Log.w(TAG, "AudioRecord was already stopped", error);
            }
        }
        if (worker != null && worker != Thread.currentThread()) {
            worker.interrupt();
            try {
                worker.join(250);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
        }
        if (recorder != null) recorder.release();

        if (wasRunning && !host.isFinishing() && !host.isDestroyed()) {
            smoothedFrequency = Float.NaN;
            listenButton.setText(R.string.tuner_start);
            stateLabel.setText(leavingScreen ? R.string.tuner_paused : R.string.tuner_ready);
            resetPitch();
        }
    }

    void onHostPause() {
        stopListening(true);
        historyGraph.setActive(false);
    }

    void onHostResume() {
        historyGraph.setActive(true);
        if (!captureRunning) updateIdleState();
    }

    void onHidden() {
        stopListening(true);
        historyGraph.setActive(false);
    }

    void onHostDestroy() {
        stopListening(true);
        historyGraph.setActive(false);
    }

    void saveInstanceState(Bundle outState) {
        outState.putBoolean("microphone_denied", permissionDenied);
    }
}
