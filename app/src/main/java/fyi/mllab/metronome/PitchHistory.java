package fyi.mllab.metronome;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

final class PitchHistory {
    static final long LOOKBACK_MILLIS = 5_000;
    static final int MAX_SAMPLES = 512;
    static final int IN_TUNE_CENTS = 3;

    private final ArrayDeque<Sample> samples = new ArrayDeque<>();

    void addPitch(long timestamp, PitchDetector.Note note) {
        add(new Sample(timestamp, note.pitch, Math.abs(note.cents) <= IN_TUNE_CENTS));
    }

    void addGap(long timestamp) {
        add(new Sample(timestamp, Double.NaN, false));
    }

    private void add(Sample sample) {
        samples.addLast(sample);
        trim(sample.timestamp);
        while (samples.size() > MAX_SAMPLES) samples.removeFirst();
    }

    void clear() {
        samples.clear();
    }

    List<Sample> snapshot(long now) {
        trim(now);
        return new ArrayList<>(samples);
    }

    private void trim(long now) {
        long cutoff = now - LOOKBACK_MILLIS;
        while (!samples.isEmpty() && samples.peekFirst().timestamp < cutoff) samples.removeFirst();
    }

    static final class Sample {
        final long timestamp;
        final double pitch;
        final boolean inTune;

        Sample(long timestamp, double pitch, boolean inTune) {
            this.timestamp = timestamp;
            this.pitch = pitch;
            this.inTune = inTune;
        }

        boolean hasPitch() {
            return Double.isFinite(pitch);
        }
    }

    static final class Range {
        private static final double PADDING = 0.25;
        private static final double MIN_HALF_SPAN = 0.75;

        final int low;
        final int high;

        private Range(int low, int high) {
            this.low = low;
            this.high = high;
        }

        static Range forSamples(List<Sample> samples) {
            double min = Double.POSITIVE_INFINITY;
            double max = Double.NEGATIVE_INFINITY;
            for (Sample sample : samples) {
                if (!sample.hasPitch()) continue;
                min = Math.min(min, sample.pitch);
                max = Math.max(max, sample.pitch);
            }
            if (min > max) min = max = PitchDetector.REFERENCE_MIDI;

            double center = (min + max) / 2;
            // Round the padded range outward to notes, not to the sample's nearest note.
            return new Range(
                    (int) Math.floor(Math.min(min - PADDING, center - MIN_HALF_SPAN)),
                    (int) Math.ceil(Math.max(max + PADDING, center + MIN_HALF_SPAN)));
        }

        float positionOf(double pitch) {
            return (float) ((pitch - low) / (high - low));
        }
    }
}
