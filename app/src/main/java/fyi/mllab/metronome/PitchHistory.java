package fyi.mllab.metronome;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

final class PitchHistory {
    static final long LOOKBACK_MILLIS = 5_000;
    static final int MAX_SAMPLES = 512;
    static final int IN_TUNE_CENTS = 3;

    private final ArrayDeque<Sample> samples = new ArrayDeque<>();

    void add(long timestamp, float cents) {
        samples.addLast(new Sample(timestamp, cents, Float.isFinite(cents)));
        trim(timestamp);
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
        final float cents;
        final boolean hasPitch;

        Sample(long timestamp, float cents, boolean hasPitch) {
            this.timestamp = timestamp;
            this.cents = cents;
            this.hasPitch = hasPitch;
        }

        boolean isInTune() {
            return hasPitch && Math.abs(cents) <= IN_TUNE_CENTS;
        }
    }
}
