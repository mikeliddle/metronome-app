package fyi.mllab.metronome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import java.util.List;

final class PitchHistoryView extends View {
    private static final long FRAME_DELAY_MILLIS = 33;

    private final PitchHistory history = new PitchHistory();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable frame = this::drawNextFrame;
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tracePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tracePath = new Path();
    private final int gridColor = 0xff566798;
    private final int labelColor = MetronomeActivity.MUTED;
    private final int inTuneColor;
    private final int offTuneColor;
    private final String lookbackLabel;
    private final String nowLabel;
    private final String inTuneLegend;
    private final String offTuneLegend;
    private boolean active;

    PitchHistoryView(Context context) {
        super(context);
        inTuneColor = context.getColor(R.color.tuner_in_tune);
        offTuneColor = context.getColor(R.color.tuner_off_tune);
        lookbackLabel = context.getString(R.string.tuner_graph_lookback_label);
        nowLabel = context.getString(R.string.tuner_graph_now_label);
        inTuneLegend = context.getString(R.string.tuner_graph_in_tune);
        offTuneLegend = context.getString(R.string.tuner_graph_off_tune);

        gridPaint.setColor(gridColor);
        gridPaint.setStrokeWidth(dp(1));
        labelPaint.setColor(labelColor);
        labelPaint.setTextSize(dp(12));
        tracePaint.setStrokeWidth(dp(3));
        tracePaint.setStyle(Paint.Style.STROKE);
        tracePaint.setStrokeCap(Paint.Cap.ROUND);
        tracePaint.setStrokeJoin(Paint.Join.ROUND);
        setContentDescription(context.getString(R.string.tuner_graph_description));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setMinimumHeight(dp(200));
    }

    void addPitch(long timestamp, PitchDetector.Note note) {
        history.addPitch(timestamp, note);
        invalidate();
    }

    void addGap(long timestamp) {
        history.addGap(timestamp);
        invalidate();
    }

    void clearHistory() {
        history.clear();
        invalidate();
    }

    void setActive(boolean active) {
        this.active = active;
        handler.removeCallbacks(frame);
        if (active) handler.post(frame);
    }

    private void drawNextFrame() {
        if (!active) return;
        invalidate();
        handler.postDelayed(frame, FRAME_DELAY_MILLIS);
    }

    @Override
    protected void onDetachedFromWindow() {
        setActive(false);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = SystemClock.uptimeMillis();
        float left = dp(42);
        float right = getWidth() - dp(8);
        float top = dp(20);
        float bottom = getHeight() - dp(60);
        if (right <= left || bottom <= top) return;

        List<PitchHistory.Sample> samples = history.snapshot(now);
        PitchHistory.Range range = PitchHistory.Range.forSamples(samples);
        drawScale(canvas, range, left, right, top, bottom);
        drawTrace(canvas, samples, range, now, left, right, top, bottom);
    }

    private void drawScale(Canvas canvas, PitchHistory.Range range,
            float left, float right, float top, float bottom) {
        float minSpacing = labelPaint.descent() - labelPaint.ascent() + dp(8);
        int step = Math.max(1, (int) Math.ceil(minSpacing * (range.high - range.low) / (bottom - top)));
        // Anchor ticks to the same notes as the range shifts.
        int first = range.low + Math.floorMod(-range.low, step);
        if (first > range.high) first = (range.low + range.high) / 2;
        for (int midi = first; midi <= range.high; midi += step) {
            float y = yFor(midi, range, top, bottom);
            gridPaint.setAlpha(90);
            canvas.drawLine(left, y, right, y, gridPaint);
            String label = PitchDetector.labelForMidi(midi);
            float baseline = y - (labelPaint.ascent() + labelPaint.descent()) / 2;
            canvas.drawText(label, left - dp(8) - labelPaint.measureText(label), baseline, labelPaint);
        }
        gridPaint.setAlpha(70);
        canvas.drawLine(left, top, left, bottom, gridPaint);
        canvas.drawLine(right, top, right, bottom, gridPaint);
        gridPaint.setAlpha(255);
        canvas.drawText(lookbackLabel, left, bottom + dp(22), labelPaint);
        canvas.drawText(nowLabel, right - labelPaint.measureText(nowLabel), bottom + dp(22), labelPaint);
        drawLegend(canvas);
    }

    private void drawLegend(Canvas canvas) {
        float gap = dp(8);
        float lineWidth = dp(14);
        float textWidth = labelPaint.measureText(inTuneLegend) + labelPaint.measureText(offTuneLegend);
        float totalWidth = lineWidth * 2 + textWidth + gap * 3;
        float x = (getWidth() - totalWidth) / 2f;
        float baseline = getHeight() - dp(6);
        float lineY = baseline - labelPaint.getTextSize() / 3f;

        tracePaint.setColor(inTuneColor);
        canvas.drawLine(x, lineY, x + lineWidth, lineY, tracePaint);
        x += lineWidth + gap;
        canvas.drawText(inTuneLegend, x, baseline, labelPaint);
        x += labelPaint.measureText(inTuneLegend) + gap;
        tracePaint.setColor(offTuneColor);
        canvas.drawLine(x, lineY, x + lineWidth, lineY, tracePaint);
        x += lineWidth + gap;
        canvas.drawText(offTuneLegend, x, baseline, labelPaint);
    }

    private void drawTrace(Canvas canvas, List<PitchHistory.Sample> samples, PitchHistory.Range range, long now,
            float left, float right, float top, float bottom) {
        PitchHistory.Sample previous = null;
        for (PitchHistory.Sample sample : samples) {
            if (!sample.hasPitch()) {
                previous = null;
                continue;
            }
            float x = xFor(sample.timestamp, now, left, right);
            float y = yFor(sample.pitch, range, top, bottom);
            boolean inTune = sample.inTune && (previous == null || previous.inTune);
            tracePaint.setColor(inTune ? inTuneColor : offTuneColor);
            if (previous != null) {
                float previousX = xFor(previous.timestamp, now, left, right);
                float previousY = yFor(previous.pitch, range, top, bottom);
                tracePath.reset();
                tracePath.moveTo(previousX, previousY);
                tracePath.quadTo(previousX, previousY, x, y);
                canvas.drawPath(tracePath, tracePaint);
            } else {
                canvas.drawPoint(x, y, tracePaint);
            }
            previous = sample;
        }
    }

    private float xFor(long timestamp, long now, float left, float right) {
        float elapsed = now - timestamp;
        float progress = 1f - elapsed / (float) PitchHistory.LOOKBACK_MILLIS;
        return left + Math.max(0, Math.min(1, progress)) * (right - left);
    }

    private float yFor(double pitch, PitchHistory.Range range, float top, float bottom) {
        return bottom - range.positionOf(pitch) * (bottom - top);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
