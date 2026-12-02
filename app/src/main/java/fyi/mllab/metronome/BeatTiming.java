package fyi.mllab.metronome;

import java.util.ArrayDeque;
import java.util.OptionalInt;

final class BeatTiming {
    static final int MIN_BPM = 30;
    static final int MAX_BPM = 300;
    static final int DEFAULT_BPM = 120;
    private static final long NANOS_PER_MINUTE = 60_000_000_000L;

    static boolean validTempo(int bpm) {
        return bpm >= MIN_BPM && bpm <= MAX_BPM;
    }

    static long periodNanos(int bpm) {
        if (!validTempo(bpm)) throw new IllegalArgumentException("Invalid BPM: " + bpm);
        return Math.round((double) NANOS_PER_MINUTE / bpm);
    }

    static long nextDeadline(long previous, long now, long period) {
        // Keep the original phase, but leave room after a late click instead of catching up in a burst.
        return previous + Math.max(1, (now - previous + period / 2) / period + 1) * period;
    }

    static final class Taps {
        private final ArrayDeque<Long> intervals = new ArrayDeque<>(4);
        private long previous = -1;

        OptionalInt record(long timeMs) {
            long interval = timeMs - previous;
            if (previous < 0 || interval > 2_500) {
                reset();
                previous = timeMs;
                return OptionalInt.empty();
            }
            if (interval < 140) return OptionalInt.empty();
            previous = timeMs;
            if (intervals.size() == 4) intervals.removeFirst();
            intervals.addLast(interval);
            long sum = 0;
            for (long sample : intervals) sum += sample;
            int bpm = (int) Math.round(60_000.0 * intervals.size() / sum);
            return OptionalInt.of(Math.max(MIN_BPM, Math.min(MAX_BPM, bpm)));
        }

        void reset() {
            previous = -1;
            intervals.clear();
        }
    }

    static final class FlashGate {
        static final int MAX_FULL_SCREEN_BPM = 180;
        // Leave headroom for display-frame quantization near the rolling-window boundary.
        private static final long WINDOW_MS = 1_050;
        private final ArrayDeque<Long> recent = new ArrayDeque<>(3);

        boolean allow(int bpm, long uptimeMs) {
            if (bpm > MAX_FULL_SCREEN_BPM) return false;
            while (!recent.isEmpty() && uptimeMs - recent.getFirst() >= WINDOW_MS) {
                recent.removeFirst();
            }
            if (recent.size() == 3) return false;
            recent.addLast(uptimeMs);
            return true;
        }
    }

    private BeatTiming() {}
}
