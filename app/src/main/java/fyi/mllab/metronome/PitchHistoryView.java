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
    private static final float MIN_CENTS = -50;
    private static final float MAX_CENTS = 50;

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
    private final String highLabel;
    private final String centerLabel;
    private final String lowLabel;
    private final String lookbackLabel;
    private final String nowLabel;
    private final String inTuneLegend;
    private final String offTuneLegend;
    private boolean active;

    PitchHistoryView(Context context) {
        super(context);
        inTuneColor = context.getColor(R.color.tuner_in_tune);
        offTuneColor = context.getColor(R.color.tuner_off_tune);
        highLabel = context.getString(R.string.tuner_graph_high_label);
        centerLabel = context.getString(R.string.tuner_graph_center_label);
        lowLabel = context.getString(R.string.tuner_graph_low_label);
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

    void addPitch(long timestamp, int cents) {
        history.add(timestamp, cents);
        invalidate();
    }

    void addGap(long timestamp) {
        history.add(timestamp, Float.NaN);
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

        drawScale(canvas, left, right, top, bottom);
        drawTrace(canvas, history.snapshot(now), now, left, right, top, bottom);
    }

    private void drawScale(Canvas canvas, float left, float right, float top, float bottom) {
        float center = (top + bottom) / 2f;
        float quarter = (bottom - top) / 4f;
        for (int i = 0; i <= 4; i++) {
            float y = top + i * quarter;
            gridPaint.setAlpha(i == 2 ? 190 : 90);
            canvas.drawLine(left, y, right, y, gridPaint);
        }
        gridPaint.setAlpha(70);
        canvas.drawLine(left, top, left, bottom, gridPaint);
        canvas.drawLine(right, top, right, bottom, gridPaint);
        gridPaint.setAlpha(255);
        canvas.drawText(highLabel, 0, top + labelPaint.getTextSize(), labelPaint);
        canvas.drawText(centerLabel, dp(10), center + labelPaint.getTextSize() / 3f, labelPaint);
        canvas.drawText(lowLabel, 0, bottom, labelPaint);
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

    private void drawTrace(Canvas canvas, List<PitchHistory.Sample> samples, long now,
            float left, float right, float top, float bottom) {
        PitchHistory.Sample previous = null;
        for (PitchHistory.Sample sample : samples) {
            if (!sample.hasPitch) {
                previous = null;
                continue;
            }
            if (previous != null) {
                boolean inTune = previous.isInTune() && sample.isInTune();
                tracePaint.setColor(inTune ? inTuneColor : offTuneColor);
                tracePath.reset();
                tracePath.moveTo(xFor(previous.timestamp, now, left, right),
                        yFor(previous.cents, top, bottom));
                tracePath.quadTo(
                        xFor(previous.timestamp, now, left, right),
                        yFor(previous.cents, top, bottom),
                        xFor(sample.timestamp, now, left, right),
                        yFor(sample.cents, top, bottom));
                canvas.drawPath(tracePath, tracePaint);
            }
            previous = sample;
        }
    }

    private float xFor(long timestamp, long now, float left, float right) {
        float elapsed = now - timestamp;
        float progress = 1f - elapsed / (float) PitchHistory.LOOKBACK_MILLIS;
        return left + Math.max(0, Math.min(1, progress)) * (right - left);
    }

    private float yFor(float cents, float top, float bottom) {
        float normalized = (Math.max(MIN_CENTS, Math.min(MAX_CENTS, cents)) - MIN_CENTS)
                / (MAX_CENTS - MIN_CENTS);
        return bottom - normalized * (bottom - top);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
