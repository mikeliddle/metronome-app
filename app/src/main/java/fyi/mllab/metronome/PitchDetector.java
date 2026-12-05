package fyi.mllab.metronome;

final class PitchDetector {
    static final int WINDOW_SIZE = 8192;
    static final int REFERENCE_MIDI = 69;
    private static final double MIN_FREQUENCY = 27.5;
    private static final double MAX_FREQUENCY = 2000;
    private static final double YIN_THRESHOLD = 0.18;
    private static final double LN_2 = Math.log(2);
    private static final String[] NOTE_NAMES = {
            "C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"
    };

    private PitchDetector() {}

    static float estimateFrequency(short[] samples, int length, int sampleRate) {
        if (samples == null || length <= 0 || length > samples.length || sampleRate <= 0) {
            return Float.NaN;
        }
        int minLag = Math.max(2, (int) Math.floor(sampleRate / MAX_FREQUENCY));
        int maxLag = Math.min(length / 2, (int) Math.ceil(sampleRate / MIN_FREQUENCY));
        if (maxLag <= minLag) return Float.NaN;

        double mean = 0;
        for (int i = 0; i < length; i++) mean += samples[i];
        mean /= length;

        double rms = 0;
        for (int i = 0; i < length; i++) {
            double value = samples[i] - mean;
            rms += value * value;
        }
        if (Math.sqrt(rms / length) < 120) return Float.NaN;

        double[] difference = new double[maxLag + 1];
        int comparisonLength = length - maxLag;
        for (int lag = 1; lag <= maxLag; lag++) {
            double sum = 0;
            for (int i = 0; i < comparisonLength; i++) {
                double delta = samples[i] - samples[i + lag];
                sum += delta * delta;
            }
            difference[lag] = sum;
        }

        double cumulativeDifference = 0;
        difference[0] = 1;
        for (int lag = 1; lag <= maxLag; lag++) {
            cumulativeDifference += difference[lag];
            difference[lag] = cumulativeDifference == 0
                    ? 1 : difference[lag] * lag / cumulativeDifference;
        }

        int candidate = -1;
        for (int lag = minLag; lag <= maxLag; lag++) {
            if (difference[lag] < YIN_THRESHOLD) {
                while (lag + 1 <= maxLag && difference[lag + 1] < difference[lag]) lag++;
                candidate = lag;
                break;
            }
        }
        if (candidate < 0) {
            double lowestDifference = YIN_THRESHOLD;
            for (int lag = minLag; lag <= maxLag; lag++) {
                if (difference[lag] < lowestDifference) {
                    lowestDifference = difference[lag];
                    candidate = lag;
                }
            }
        }
        if (candidate < 0) return Float.NaN;

        double refinedLag = candidate;
        if (candidate > 1 && candidate < maxLag) {
            double before = difference[candidate - 1];
            double center = difference[candidate];
            double after = difference[candidate + 1];
            double denominator = before - 2 * center + after;
            if (denominator != 0) {
                refinedLag += 0.5 * (before - after) / denominator;
            }
        }
        double frequency = sampleRate / refinedLag;
        return frequency >= MIN_FREQUENCY * 0.97 && frequency <= MAX_FREQUENCY * 1.03
                ? (float) frequency : Float.NaN;
    }

    static Note noteForFrequency(double frequency) {
        if (!Double.isFinite(frequency) || frequency <= 0) return null;
        double pitch = REFERENCE_MIDI + 12 * Math.log(frequency / 440.0) / LN_2;
        int midi = (int) Math.round(pitch);
        double noteFrequency = 440.0 * Math.pow(2, (midi - REFERENCE_MIDI) / 12.0);
        int cents = (int) Math.round(1200 * Math.log(frequency / noteFrequency) / LN_2);
        return new Note(labelForMidi(midi), cents, pitch);
    }

    static String labelForMidi(int midi) {
        int noteIndex = Math.floorMod(midi, NOTE_NAMES.length);
        int octave = Math.floorDiv(midi, NOTE_NAMES.length) - 1;
        return NOTE_NAMES[noteIndex] + octave;
    }

    static final class Note {
        final String label;
        final int cents;
        final double pitch;

        Note(String label, int cents, double pitch) {
            this.label = label;
            this.cents = cents;
            this.pitch = pitch;
        }
    }
}
