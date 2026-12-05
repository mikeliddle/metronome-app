package fyi.mllab.metronome;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class PitchDetectorTest {
    private static final int SAMPLE_RATE = 44_100;

    @Test
    public void estimatesLowMidAndHighChromaticTones() {
        assertFrequency(27.5, 1.0);
        assertFrequency(440.0, 1.0);
        assertFrequency(1174.66, 2.0);
        assertFrequency(1975.53, 5.0);
    }

    @Test
    public void rejectsSilenceAndMapsA440ToTheReferenceNote() {
        short[] silence = new short[PitchDetector.WINDOW_SIZE];
        assertTrue(Float.isNaN(PitchDetector.estimateFrequency(silence, silence.length, SAMPLE_RATE)));
        assertTrue(Float.isNaN(PitchDetector.estimateFrequency(silence, 0, SAMPLE_RATE)));

        PitchDetector.Note a4 = PitchDetector.noteForFrequency(440);
        assertEquals("A4", a4.label);
        assertEquals(0, a4.cents);
        assertEquals("A#4", PitchDetector.noteForFrequency(440 * Math.pow(2, 1.0 / 12)).label);
        assertNull(PitchDetector.noteForFrequency(Double.NaN));

        short[] noise = new short[PitchDetector.WINDOW_SIZE];
        Random random = new Random(7);
        for (int i = 0; i < noise.length; i++) noise[i] = (short) random.nextInt(10_000);
        assertTrue(Float.isNaN(PitchDetector.estimateFrequency(noise, noise.length, SAMPLE_RATE)));
    }

    private static void assertFrequency(double expected, double tolerance) {
        short[] samples = new short[PitchDetector.WINDOW_SIZE];
        for (int i = 0; i < samples.length; i++) {
            double phase = 2 * Math.PI * expected * i / SAMPLE_RATE;
            samples[i] = (short) (12000 * Math.sin(phase) + 3500 * Math.sin(2 * phase));
        }
        float actual = PitchDetector.estimateFrequency(samples, samples.length, SAMPLE_RATE);
        assertEquals(expected, actual, tolerance);
    }
}
