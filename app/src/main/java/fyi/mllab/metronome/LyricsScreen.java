package fyi.mllab.metronome;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.slider.Slider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

final class LyricsScreen extends ToolScreen {
    private static final String SHEET_IDS = "lyrics_sheet_ids";
    private static final String SELECTED_SHEET = "lyrics_selected_sheet";
    private static final String SHEET_TITLE_PREFIX = "lyrics_sheet_title_";
    private static final String SHEET_TEXT_PREFIX = "lyrics_sheet_text_";
    private static final String SCROLL_SPEED = "lyrics_scroll_speed";
    private static final String TEXT_SIZE = "lyrics_text_size";
    private static final int MIN_SCROLL_SPEED = 10;
    private static final int MAX_SCROLL_SPEED = 120;
    private static final float MIN_TEXT_SIZE = 14;
    private static final float MAX_TEXT_SIZE = 48;
    private static final float DEFAULT_TEXT_SIZE = 26;
    private static final int DEFAULT_SCROLL_SPEED = 40;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable scrollFrame = this::scrollFrame;
    private LyricsLibrary library;
    private Button selectSheetButton;
    private Button newSheetButton;
    private Button editButton;
    private Button deleteButton;
    private Button saveButton;
    private Button cancelButton;
    private Button autoScrollButton;
    private LinearLayout sheetActions;
    private LinearLayout scrollControls;
    private LinearLayout speedControls;
    private LinearLayout editActions;
    private EditText titleEditor;
    private EditText lyricsEditor;
    private TextView lyricsText;
    private TextView speedLabel;
    private ZoomScrollView lyricsScroll;
    private ScrollView editorScroll;
    private Slider speedSlider;
    private boolean editing;
    private boolean autoScrolling;
    private int scrollSpeed;
    private float textSize;
    private float fractionalScroll;
    private long lastScrollFrame;

    LyricsScreen(MainActivity host) {
        super(host);
        library = loadLibrary();
        scrollSpeed = clamp(preferences.getInt(SCROLL_SPEED, DEFAULT_SCROLL_SPEED),
                MIN_SCROLL_SPEED, MAX_SCROLL_SPEED);
        textSize = clamp(preferences.getFloat(TEXT_SIZE, DEFAULT_TEXT_SIZE), MIN_TEXT_SIZE, MAX_TEXT_SIZE);
        buildScreen();
        render();
    }

    private LyricsLibrary loadLibrary() {
        Set<String> storedIds = preferences.getStringSet(SHEET_IDS, Collections.emptySet());
        ArrayList<LyricsLibrary.Sheet> sheets = new ArrayList<>();
        for (String id : new HashSet<>(storedIds)) {
            String title = preferences.getString(SHEET_TITLE_PREFIX + id, null);
            if (title == null) continue;
            sheets.add(new LyricsLibrary.Sheet(id, title,
                    preferences.getString(SHEET_TEXT_PREFIX + id, "")));
        }
        sheets.sort(Comparator.comparing(sheet -> sheet.title, String.CASE_INSENSITIVE_ORDER));
        return new LyricsLibrary(sheets, preferences.getString(SELECTED_SHEET, null));
    }

    private void saveLibrary() {
        Set<String> oldIds = new HashSet<>(preferences.getStringSet(SHEET_IDS, Collections.emptySet()));
        Set<String> currentIds = new HashSet<>();
        SharedPreferences.Editor updates = preferences.edit();
        for (LyricsLibrary.Sheet sheet : library.sheets()) {
            currentIds.add(sheet.id);
            updates.putString(SHEET_TITLE_PREFIX + sheet.id, sheet.title);
            updates.putString(SHEET_TEXT_PREFIX + sheet.id, sheet.lyrics);
        }
        for (String oldId : oldIds) {
            if (!currentIds.contains(oldId)) {
                updates.remove(SHEET_TITLE_PREFIX + oldId);
                updates.remove(SHEET_TEXT_PREFIX + oldId);
            }
        }
        LyricsLibrary.Sheet selected = library.selected();
        if (selected == null) updates.remove(SELECTED_SHEET);
        else updates.putString(SELECTED_SHEET, selected.id);
        updates.putStringSet(SHEET_IDS, currentIds).apply();
    }

    private void buildScreen() {
        LinearLayout shell = column();
        shell.setPadding(dp(16), 0, dp(16), 0);

        newSheetButton = button(R.string.new_lyrics, CANVAS, PEACH, 12);
        newSheetButton.setOnClickListener(v -> createSheet());
        addView(host.screenHeader(R.string.lyrics_title, newSheetButton),
                new LinearLayout.LayoutParams(MATCH, dp(64)));

        sheetActions = new LinearLayout(host);
        sheetActions.setGravity(Gravity.CENTER_VERTICAL);
        sheetActions.setPadding(0, dp(8), 0, dp(8));
        selectSheetButton = button(R.string.no_lyrics, INK, PAD, 12);
        selectSheetButton.setOnClickListener(v -> chooseSheet());
        sheetActions.addView(selectSheetButton, new LinearLayout.LayoutParams(0, WRAP, 1));
        editButton = button(R.string.edit_lyrics, MUTED, Color.TRANSPARENT, 12);
        editButton.setOnClickListener(v -> beginEditing());
        sheetActions.addView(editButton, new LinearLayout.LayoutParams(WRAP, WRAP));
        deleteButton = button(R.string.delete_lyrics, MUTED, Color.TRANSPARENT, 12);
        deleteButton.setOnClickListener(v -> confirmDelete());
        sheetActions.addView(deleteButton, new LinearLayout.LayoutParams(WRAP, WRAP));
        shell.addView(sheetActions, new LinearLayout.LayoutParams(MATCH, WRAP));

        editActions = new LinearLayout(host);
        editActions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        editActions.setVisibility(View.GONE);
        saveButton = button(R.string.save_lyrics, CANVAS, PEACH, 12);
        saveButton.setOnClickListener(v -> saveEditing());
        editActions.addView(saveButton);
        cancelButton = button(R.string.cancel, MUTED, Color.TRANSPARENT, 12);
        cancelButton.setOnClickListener(v -> cancelEditing());
        editActions.addView(cancelButton);
        shell.addView(editActions, new LinearLayout.LayoutParams(MATCH, WRAP));

        titleEditor = new EditText(host);
        titleEditor.setSingleLine(true);
        titleEditor.setTextColor(INK);
        titleEditor.setHintTextColor(MUTED);
        titleEditor.setHint(R.string.lyrics_title_hint);
        titleEditor.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        titleEditor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        titleEditor.setPadding(dp(12), 0, dp(12), 0);
        titleEditor.setMinHeight(dp(56));
        titleEditor.setVisibility(View.GONE);
        shell.addView(titleEditor, new LinearLayout.LayoutParams(MATCH, WRAP));

        FrameLayout body = new FrameLayout(host);
        shell.addView(body, new LinearLayout.LayoutParams(MATCH, 0, 1));
        lyricsScroll = new ZoomScrollView(host);
        lyricsScroll.setFillViewport(true);
        lyricsText = new TextView(host);
        lyricsText.setTextColor(INK);
        lyricsText.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize);
        lyricsText.setLineSpacing(dp(6), 1.12f);
        lyricsText.setPadding(dp(16), dp(12), dp(16), dp(24));
        lyricsScroll.addView(lyricsText, new ScrollView.LayoutParams(MATCH, WRAP));
        body.addView(lyricsScroll, new FrameLayout.LayoutParams(MATCH, MATCH));

        editorScroll = new ScrollView(host);
        editorScroll.setFillViewport(true);
        lyricsEditor = new EditText(host);
        lyricsEditor.setTextColor(INK);
        lyricsEditor.setHintTextColor(MUTED);
        lyricsEditor.setHint(R.string.lyrics_content_hint);
        lyricsEditor.setGravity(Gravity.TOP | Gravity.START);
        lyricsEditor.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize);
        lyricsEditor.setLineSpacing(dp(6), 1.12f);
        lyricsEditor.setPadding(dp(16), dp(12), dp(16), dp(24));
        lyricsEditor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editorScroll.addView(lyricsEditor, new ScrollView.LayoutParams(MATCH, WRAP));
        editorScroll.setVisibility(View.GONE);
        body.addView(editorScroll, new FrameLayout.LayoutParams(MATCH, MATCH));

        scrollControls = new LinearLayout(host);
        scrollControls.setGravity(Gravity.CENTER_VERTICAL);
        var scrollTitle = label(R.string.autoscroll, 16, MUTED, "sans-serif-medium");
        scrollControls.addView(scrollTitle, new LinearLayout.LayoutParams(0, WRAP, 1));
        autoScrollButton = button(R.string.start_autoscroll, CANVAS, PEACH, 12);
        autoScrollButton.setOnClickListener(v -> toggleAutoScroll());
        scrollControls.addView(autoScrollButton, new LinearLayout.LayoutParams(WRAP, WRAP));
        shell.addView(scrollControls, new LinearLayout.LayoutParams(MATCH, WRAP));

        speedControls = new LinearLayout(host);
        speedControls.setGravity(Gravity.CENTER_VERTICAL);
        speedLabel = label(R.string.scroll_speed_value, 14, MUTED, "sans-serif");
        speedControls.addView(speedLabel, new LinearLayout.LayoutParams(dp(84), WRAP));
        speedSlider = new Slider(host);
        speedSlider.setValueFrom(MIN_SCROLL_SPEED);
        speedSlider.setValueTo(MAX_SCROLL_SPEED);
        speedSlider.setStepSize(1);
        speedSlider.setValue(scrollSpeed);
        speedSlider.setContentDescription(getString(R.string.scroll_speed));
        speedSlider.addOnChangeListener((slider, value, fromUser) -> {
            scrollSpeed = Math.round(value);
            updateSpeedLabel();
            if (fromUser) preferences.edit().putInt(SCROLL_SPEED, scrollSpeed).apply();
        });
        speedControls.addView(speedSlider, new LinearLayout.LayoutParams(0, dp(48), 1));
        shell.addView(speedControls, new LinearLayout.LayoutParams(MATCH, WRAP));

        addView(shell, new LinearLayout.LayoutParams(MATCH, 0, 1));
    }

    private void render() {
        if (editing) return;
        LyricsLibrary.Sheet selected = library.selected();
        boolean hasSheet = selected != null;
        selectSheetButton.setText(hasSheet ? selected.title : getString(R.string.no_lyrics));
        selectSheetButton.setEnabled(hasSheet && library.sheets().size() > 1);
        editButton.setEnabled(hasSheet);
        deleteButton.setEnabled(hasSheet);
        autoScrollButton.setEnabled(hasSheet && !selected.lyrics.isEmpty());
        lyricsText.setText(hasSheet && !selected.lyrics.isEmpty()
                ? selected.lyrics : getString(R.string.lyrics_empty_state));
        lyricsText.setGravity(hasSheet && !selected.lyrics.isEmpty()
                ? Gravity.TOP | Gravity.START : Gravity.CENTER);
        lyricsText.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize);
        lyricsScroll.scrollTo(0, 0);
        updateSpeedLabel();
        lyricsScroll.post(() -> autoScrollButton.setEnabled(
                hasSheet && !selected.lyrics.isEmpty() && scrollLimit() > 0));
    }

    private void chooseSheet() {
        var sheets = library.sheets();
        if (sheets.size() < 2) return;
        String[] titles = new String[sheets.size()];
        int selectedIndex = 0;
        for (int i = 0; i < sheets.size(); i++) {
            titles[i] = sheets.get(i).title;
            if (sheets.get(i).id.equals(library.selected().id)) selectedIndex = i;
        }
        new AlertDialog.Builder(host)
                .setTitle(R.string.choose_lyrics)
                .setSingleChoiceItems(titles, selectedIndex, (dialog, which) -> {
                    library.select(sheets.get(which).id);
                    saveLibrary();
                    render();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void createSheet() {
        EditText title = new EditText(host);
        title.setSingleLine(true);
        title.setHint(R.string.lyrics_title_hint);
        title.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        FrameLayout field = new FrameLayout(host);
        field.setPadding(dp(24), dp(8), dp(24), 0);
        field.addView(title, new FrameLayout.LayoutParams(MATCH, WRAP));
        AlertDialog dialog = new AlertDialog.Builder(host)
                .setTitle(R.string.new_lyrics)
                .setView(field)
                .setPositiveButton(R.string.create_lyrics, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String name = title.getText().toString().trim();
                if (name.isEmpty()) {
                    title.setError(getString(R.string.lyrics_title_required));
                    return;
                }
                library.add(UUID.randomUUID().toString(), name);
                saveLibrary();
                dialog.dismiss();
                beginEditing();
            });
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        title.requestFocus();
    }

    private void beginEditing() {
        LyricsLibrary.Sheet selected = library.selected();
        if (selected == null) return;
        stopAutoScroll();
        editing = true;
        titleEditor.setText(selected.title);
        lyricsEditor.setText(selected.lyrics);
        titleEditor.setVisibility(View.VISIBLE);
        lyricsScroll.setVisibility(View.GONE);
        editorScroll.setVisibility(View.VISIBLE);
        newSheetButton.setVisibility(View.GONE);
        selectSheetButton.setVisibility(View.GONE);
        editButton.setVisibility(View.GONE);
        deleteButton.setVisibility(View.GONE);
        sheetActions.setVisibility(View.GONE);
        editActions.setVisibility(View.VISIBLE);
        scrollControls.setVisibility(View.GONE);
        speedControls.setVisibility(View.GONE);
        host.setBottomNavigationVisible(false);
    }

    private void saveEditing() {
        LyricsLibrary.Sheet selected = library.selected();
        if (selected == null) return;
        if (!library.update(selected.id, titleEditor.getText().toString(),
                lyricsEditor.getText().toString())) return;
        saveLibrary();
        endEditing();
    }

    private void cancelEditing() {
        endEditing();
    }

    private void endEditing() {
        InputMethodManager inputMethod = host.getSystemService(InputMethodManager.class);
        if (inputMethod != null) {
            inputMethod.hideSoftInputFromWindow(lyricsEditor.getWindowToken(), 0);
            inputMethod.hideSoftInputFromWindow(titleEditor.getWindowToken(), 0);
        }
        lyricsEditor.clearFocus();
        titleEditor.clearFocus();
        editing = false;
        titleEditor.setVisibility(View.GONE);
        editorScroll.setVisibility(View.GONE);
        lyricsScroll.setVisibility(View.VISIBLE);
        newSheetButton.setVisibility(View.VISIBLE);
        selectSheetButton.setVisibility(View.VISIBLE);
        editButton.setVisibility(View.VISIBLE);
        deleteButton.setVisibility(View.VISIBLE);
        editActions.setVisibility(View.GONE);
        sheetActions.setVisibility(View.VISIBLE);
        scrollControls.setVisibility(View.VISIBLE);
        speedControls.setVisibility(View.VISIBLE);
        host.setBottomNavigationVisible(true);
        render();
    }

    private void confirmDelete() {
        LyricsLibrary.Sheet selected = library.selected();
        if (selected == null) return;
        new AlertDialog.Builder(host)
                .setTitle(R.string.delete_lyrics)
                .setMessage(getString(R.string.delete_lyrics_confirmation, selected.title))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete_lyrics, (dialog, which) -> {
                    library.delete(selected.id);
                    saveLibrary();
                    render();
                })
                .show();
    }

    private void toggleAutoScroll() {
        if (autoScrolling) {
            stopAutoScroll();
            return;
        }
        if (scrollLimit() <= 0) return;
        if (lyricsScroll.getScrollY() >= scrollLimit()) lyricsScroll.scrollTo(0, 0);
        autoScrolling = true;
        fractionalScroll = 0;
        lastScrollFrame = SystemClock.uptimeMillis();
        autoScrollButton.setText(R.string.pause_autoscroll);
        handler.post(scrollFrame);
    }

    private void scrollFrame() {
        if (!autoScrolling) return;
        long now = SystemClock.uptimeMillis();
        float elapsedSeconds = Math.max(0, now - lastScrollFrame) / 1000f;
        lastScrollFrame = now;
        fractionalScroll += scrollSpeed * getResources().getDisplayMetrics().density * elapsedSeconds;
        int distance = (int) fractionalScroll;
        if (distance > 0) {
            fractionalScroll -= distance;
            lyricsScroll.scrollBy(0, distance);
        }
        if (lyricsScroll.getScrollY() >= scrollLimit()) stopAutoScroll();
        else handler.postDelayed(scrollFrame, 16);
    }

    private int scrollLimit() {
        if (lyricsScroll.getChildCount() == 0) return 0;
        return Math.max(0, lyricsScroll.getChildAt(0).getHeight() - lyricsScroll.getHeight());
    }

    private void stopAutoScroll() {
        autoScrolling = false;
        handler.removeCallbacks(scrollFrame);
        if (autoScrollButton != null) autoScrollButton.setText(R.string.start_autoscroll);
    }

    private void updateSpeedLabel() {
        if (speedLabel != null) speedLabel.setText(getString(R.string.scroll_speed_value, scrollSpeed));
    }

    private void updateZoom(float newTextSize) {
        textSize = clamp(newTextSize, MIN_TEXT_SIZE, MAX_TEXT_SIZE);
        lyricsText.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize);
        lyricsEditor.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize);
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    void onHostPause() {
        if (editing) saveEditing();
        stopAutoScroll();
    }

    void onHidden() {
        stopAutoScroll();
    }

    void onHostDestroy() {
        stopAutoScroll();
    }

    private final class ZoomScrollView extends ScrollView {
        private final ScaleGestureDetector scaleDetector;

        ZoomScrollView(Context context) {
            super(context);
            setVerticalScrollBarEnabled(false);
            scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector detector) {
                    updateZoom(textSize * detector.getScaleFactor());
                    return true;
                }

                @Override
                public void onScaleEnd(ScaleGestureDetector detector) {
                    preferences.edit().putFloat(TEXT_SIZE, textSize).apply();
                }
            });
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent event) {
            if (event.getPointerCount() > 1) return true;
            return super.onInterceptTouchEvent(event);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) stopAutoScroll();
            scaleDetector.onTouchEvent(event);
            if (event.getPointerCount() > 1 || scaleDetector.isInProgress()) return true;
            return super.onTouchEvent(event);
        }
    }
}
