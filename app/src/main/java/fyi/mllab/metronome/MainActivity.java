package fyi.mllab.metronome;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.SoundPool;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.text.NumberFormat;

public final class MainActivity extends MetronomeActivity {
    private static final String TAG = "Metronome";
    private static final BeatTiming.FlashGate FLASH_GATE = new BeatTiming.FlashGate();
    private static final long LAUNCH_SETTLE_MS = 1_050;
    private static final long FIRST_ACTIVITY_MS = SystemClock.uptimeMillis();
    private static final long NANOS_PER_MS = 1_000_000;
    private static final long PULSE_MS = 72;
    private static final String STATE_SELECTED_DESTINATION = "selected_destination";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final BeatTiming.Taps taps = new BeatTiming.Taps();
    private final Runnable tick = this::playBeat;
    private final Runnable clearPulse = this::clearPulse;
    private SoundPool sound;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private boolean audioReady;
    private boolean playing;
    private boolean editingTempo;
    private boolean resumed;
    private Bundle restoredState;
    private int click;
    private int clickStream;
    private int bpm;
    private int selectedDestination = NAV_METRONOME;
    private String launchProbe;
    private long deadline;
    private long lastClickAt;
    private Button tempo;
    private Button transport;
    private View beatLight;
    private View fullFlash;
    private FrameLayout contentContainer;
    private View metronomeScreen;
    private View currentScreenView;
    private LyricsScreen lyricsScreen;
    private TunerScreen tunerScreen;
    private SettingsScreen settingsScreen;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        restoredState = state;
        launchProbe = getIntent().getStringExtra("launch_probe");
        int initialDestination = state == null
                ? NAV_METRONOME : state.getInt(STATE_SELECTED_DESTINATION, NAV_METRONOME);
        if (!isDestination(initialDestination)) initialDestination = NAV_METRONOME;
        bpm = preferences.getInt(TEMPO, BeatTiming.DEFAULT_BPM);
        buildScreen();
        updateTempo();
        prepareAudio();
        if (initialDestination != NAV_METRONOME) selectDestination(initialDestination);
    }

    private void buildScreen() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(CANVAS);
        LinearLayout appShell = column();
        fitSystemBars(appShell, 0, 0);

        contentContainer = new FrameLayout(this);
        appShell.addView(contentContainer, new LinearLayout.LayoutParams(MATCH, 0, 1));

        LinearLayout shell = column();
        shell.addView(screenHeader(R.string.nav_metronome, null),
                new LinearLayout.LayoutParams(MATCH, dp(64)));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        shell.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));

        LinearLayout face = column();
        scroll.addView(face, new ScrollView.LayoutParams(MATCH, WRAP));

        LinearLayout upper = column();
        upper.setMinimumHeight(dp(280));
        upper.setPadding(dp(20), dp(6), dp(20), dp(22));
        face.addView(upper, new LinearLayout.LayoutParams(MATCH, WRAP, 1));

        LinearLayout dial = column();
        dial.setGravity(Gravity.CENTER);
        upper.addView(dial, new LinearLayout.LayoutParams(MATCH, WRAP, 1));
        tempo = button(R.string.bpm, INK, Color.TRANSPARENT, 20);
        tempo.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        tempo.setIncludeFontPadding(false);
        tempo.setLetterSpacing(-0.035f);
        tempo.setMaxLines(1);
        tempo.setAutoSizeTextTypeUniformWithConfiguration(36, 112, 2, TypedValue.COMPLEX_UNIT_SP);
        tempo.setOnClickListener(v -> openTempoEditor());
        dial.addView(tempo, new LinearLayout.LayoutParams(MATCH, dp(116)));

        LinearLayout readout = new LinearLayout(this);
        readout.setGravity(Gravity.CENTER);
        View balance = new View(this);
        readout.addView(balance, new LinearLayout.LayoutParams(dp(24), dp(14)));
        var units = label(R.string.bpm, 14, MUTED, "sans-serif-medium");
        units.setLetterSpacing(0.13f);
        units.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        readout.addView(units);
        beatLight = new View(this);
        beatLight.setBackground(shape(LINE, 8));
        var lightParams = new LinearLayout.LayoutParams(dp(14), dp(14));
        lightParams.setMarginStart(dp(10));
        readout.addView(beatLight, lightParams);
        dial.addView(readout, new LinearLayout.LayoutParams(WRAP, WRAP));

        transport = button(R.string.loading_click, CANVAS, PEACH, 14);
        transport.setEnabled(false);
        transport.setMinimumHeight(dp(52));
        transport.setMinWidth(dp(152));
        transport.setMinimumWidth(dp(152));
        transport.setOnClickListener(v -> {
            if (playing) stopPlayback();
            else requestPlayback();
        });
        var transportParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        transportParams.gravity = Gravity.CENTER_HORIZONTAL;
        transportParams.topMargin = dp(14);
        upper.addView(transport, transportParams);

        View divider = new View(this);
        divider.setBackgroundColor(LINE);
        face.addView(divider, new LinearLayout.LayoutParams(MATCH, dp(1)));
        FrameLayout pad = new FrameLayout(this);
        pad.setMinimumHeight(dp(188));
        LinearLayout padLabel = column();
        padLabel.setGravity(Gravity.CENTER);
        padLabel.setPadding(dp(24), dp(18), dp(24), dp(18));
        padLabel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        LinearLayout marks = new LinearLayout(this);
        marks.setGravity(Gravity.CENTER);
        for (int height : new int[]{8, 15, 24, 15, 8}) {
            View mark = new View(this);
            mark.setBackground(shape(height == 24 ? PEACH : LINE, 2));
            var markParams = new LinearLayout.LayoutParams(dp(3), dp(height));
            markParams.setMargins(dp(4), 0, dp(4), 0);
            marks.addView(mark, markParams);
        }
        padLabel.addView(marks, new LinearLayout.LayoutParams(WRAP, dp(24)));
        var tapTitle = label(R.string.tap_tempo, 24, INK, "sans-serif-medium");
        tapTitle.setGravity(Gravity.CENTER);
        tapTitle.setPadding(0, dp(12), 0, dp(4));
        padLabel.addView(tapTitle);
        var tapHint = label(R.string.tap_hint, 15, MUTED, "sans-serif");
        tapHint.setGravity(Gravity.CENTER);
        padLabel.addView(tapHint);
        pad.addView(padLabel, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER));

        Button tap = button(R.string.tap_tempo, Color.TRANSPARENT, PAD, 0);
        tap.setText(null);
        tap.setSoundEffectsEnabled(false);
        tap.setContentDescription(getString(R.string.tap_accessibility));
        tap.setOnClickListener(v -> taps.record(SystemClock.uptimeMillis()).ifPresent(this::setTempo));
        pad.addView(tap, 0, new FrameLayout.LayoutParams(MATCH, MATCH));
        face.addView(pad, new LinearLayout.LayoutParams(MATCH, WRAP, 1));

        metronomeScreen = shell;
        currentScreenView = metronomeScreen;
        contentContainer.addView(shell, new FrameLayout.LayoutParams(MATCH, MATCH));
        appShell.addView(bottomNavigation(NAV_METRONOME), new LinearLayout.LayoutParams(MATCH, WRAP));
        root.addView(appShell, new FrameLayout.LayoutParams(MATCH, MATCH));

        fullFlash = new View(this);
        fullFlash.setBackgroundColor(Color.WHITE);
        fullFlash.setVisibility(View.INVISIBLE);
        fullFlash.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(fullFlash, new FrameLayout.LayoutParams(MATCH, MATCH));
        setContentView(root);
    }

    void selectDestination(int destination) {
        if (!isDestination(destination) || destination == selectedDestination) return;

        if (selectedDestination == NAV_METRONOME) {
            stopPlayback();
            taps.reset();
        } else if (selectedDestination == NAV_LYRICS && lyricsScreen != null) {
            lyricsScreen.onHidden();
        } else if (selectedDestination == NAV_TUNER && tunerScreen != null) {
            tunerScreen.onHidden();
        }

        View next = screenFor(destination);
        currentScreenView.setVisibility(View.GONE);
        if (next.getParent() == null) {
            contentContainer.addView(next, new FrameLayout.LayoutParams(MATCH, MATCH));
        }
        next.setVisibility(View.VISIBLE);
        currentScreenView = next;
        selectedDestination = destination;
        setBottomNavigationSelection(destination);
        if (destination == NAV_TUNER) tunerScreen.onHostResume();
    }

    private View screenFor(int destination) {
        if (destination == NAV_LYRICS) {
            if (lyricsScreen == null) lyricsScreen = new LyricsScreen(this);
            return lyricsScreen;
        }
        if (destination == NAV_TUNER) {
            if (tunerScreen == null) tunerScreen = new TunerScreen(this, restoredState);
            return tunerScreen;
        }
        if (destination == NAV_SETTINGS) {
            if (settingsScreen == null) settingsScreen = new SettingsScreen(this);
            return settingsScreen;
        }
        return metronomeScreen;
    }

    private static boolean isDestination(int destination) {
        return destination == NAV_METRONOME || destination == NAV_LYRICS
                || destination == NAV_TUNER || destination == NAV_SETTINGS;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (tunerScreen != null) tunerScreen.onRequestPermissionsResult(requestCode, grantResults);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putInt(STATE_SELECTED_DESTINATION, selectedDestination);
        if (tunerScreen != null) tunerScreen.saveInstanceState(state);
        super.onSaveInstanceState(state);
    }

    private void updateTempo() {
        tempo.setText(NumberFormat.getIntegerInstance().format(bpm));
        tempo.setContentDescription(getResources().getQuantityString(R.plurals.edit_tempo_accessibility, bpm, bpm));
    }

    private void setTempo(int value) {
        if (bpm == value) return;
        bpm = value;
        preferences.edit().putInt(TEMPO, bpm).apply();
        updateTempo();
        if (playing) {
            handler.removeCallbacks(tick);
            deadline = Math.max(now(), lastClickAt + BeatTiming.periodNanos(bpm));
            scheduleBeat();
        }
    }

    private void openTempoEditor() {
        editingTempo = true;
        clearPulse();
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        input.setHint(R.string.tempo_input_hint);
        input.setText(NumberFormat.getIntegerInstance().format(bpm));
        input.selectAll();
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        FrameLayout field = new FrameLayout(this);
        field.setPadding(dp(24), dp(8), dp(24), 0);
        field.addView(input, new FrameLayout.LayoutParams(MATCH, WRAP));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.change_tempo)
                .setView(field)
                .setPositiveButton(R.string.set_tempo, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnDismissListener(d -> editingTempo = false);
        input.requestFocus();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
        Runnable submit = () -> {
            String text = input.getText().toString();
            int value;
            try {
                value = text.isEmpty() ? 0 : Integer.parseInt(text);
            } catch (NumberFormatException e) {
                value = 0;
            }
            if (!BeatTiming.validTempo(value)) {
                input.setError(getString(R.string.tempo_range, BeatTiming.MIN_BPM, BeatTiming.MAX_BPM));
                return;
            }
            taps.reset();
            setTempo(value);
            dialog.dismiss();
        };
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> submit.run());
        input.setOnEditorActionListener((v, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
            submit.run();
            return true;
        });
    }

    private void prepareAudio() {
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        audio = getSystemService(AudioManager.class);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(change -> {
                    if (change < 0) stopPlayback();
                }, handler)
                .build();
        sound = new SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attributes).build();
        sound.setOnLoadCompleteListener((pool, sample, status) -> {
            if (sound != pool || sample != click) return;
            if (status != 0) {
                showAudioLoadError("SoundPool load status " + status);
                return;
            }
            audioReady = true;
            transport.setText(R.string.start);
            transport.setEnabled(true);
            if (launchProbe != null) Log.i(TAG, "BENCH_USABLE:" + launchProbe);
        });
        click = sound.load(this, R.raw.click, 1);
        if (click == 0) showAudioLoadError("SoundPool did not queue the click sample");
    }

    private void showAudioLoadError(String message) {
        Log.e(TAG, message);
        transport.setText(R.string.audio_unavailable);
    }

    private boolean canFlash() {
        return flashEnabled() && ValueAnimator.areAnimatorsEnabled();
    }

    private void requestPlayback() {
        if (!canFlash() || preferences.getBoolean(NOTICE, false)) {
            startPlayback();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.flash_notice_title)
                .setMessage(R.string.flash_notice_message)
                .setPositiveButton(R.string.start_with_flashes, (d, which) -> {
                    preferences.edit().putBoolean(NOTICE, true).apply();
                    startPlayback();
                })
                .setNeutralButton(R.string.start_without_flashes, (d, which) -> {
                    preferences.edit().putBoolean(FLASH, false).apply();
                    startPlayback();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void startPlayback() {
        if (!resumed || !audioReady || playing) return;
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            Log.w(TAG, "Audio focus was not granted");
            new AlertDialog.Builder(this).setMessage(R.string.audio_focus_failed)
                    .setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        playing = true;
        transport.setText(R.string.stop);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        deadline = now();
        playBeat();
    }

    private void playBeat() {
        if (!playing) return;
        long period = BeatTiming.periodNanos(bpm);
        long current = now();
        if (current - deadline < period / 2) {
            clickStream = sound.play(click, 1, 1, 1, 0, 1);
            if (clickStream == 0) {
                Log.e(TAG, "SoundPool could not play the loaded click");
                stopPlayback();
                new AlertDialog.Builder(this).setMessage(R.string.audio_unavailable)
                        .setPositiveButton(android.R.string.ok, null).show();
                return;
            }
            lastClickAt = current;
            showPulse();
        }
        deadline = BeatTiming.nextDeadline(deadline, current, period);
        scheduleBeat();
    }

    private void scheduleBeat() {
        handler.postAtTime(tick, (deadline + NANOS_PER_MS - 1) / NANOS_PER_MS);
    }

    private static long now() {
        return SystemClock.uptimeMillis() * NANOS_PER_MS;
    }

    private void showPulse() {
        beatLight.setBackgroundTintList(android.content.res.ColorStateList.valueOf(PEACH));
        long uptime = SystemClock.uptimeMillis();
        if (!editingTempo && canFlash() && preferences.getBoolean(NOTICE, false)
                && uptime - FIRST_ACTIVITY_MS >= LAUNCH_SETTLE_MS && FLASH_GATE.allow(bpm, uptime)) {
            fullFlash.setVisibility(View.VISIBLE);
        }
        handler.removeCallbacks(clearPulse);
        handler.postDelayed(clearPulse, PULSE_MS);
    }

    private void clearPulse() {
        fullFlash.setVisibility(View.INVISIBLE);
        beatLight.setBackgroundTintList(null);
    }

    private void stopPlayback() {
        if (!playing) return;
        playing = false;
        handler.removeCallbacks(tick);
        handler.removeCallbacks(clearPulse);
        clearPulse();
        if (clickStream != 0) {
            sound.stop(clickStream);
            clickStream = 0;
        }
        audio.abandonAudioFocusRequest(focus);
        transport.setText(R.string.start);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (selectedDestination == NAV_TUNER && tunerScreen != null) tunerScreen.onHostResume();
    }

    @Override
    protected void onPause() {
        resumed = false;
        stopPlayback();
        if (lyricsScreen != null) lyricsScreen.onHostPause();
        if (tunerScreen != null) tunerScreen.onHostPause();
        taps.reset();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (lyricsScreen != null) lyricsScreen.onHostDestroy();
        if (tunerScreen != null) tunerScreen.onHostDestroy();
        sound.release();
        sound = null;
        super.onDestroy();
    }
}
