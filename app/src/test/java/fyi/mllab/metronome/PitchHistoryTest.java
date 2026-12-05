package fyi.mllab.metronome;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PitchHistoryTest {
    @Test
    public void snapshotRetainsOnlyTheFiveSecondLookback() {
        PitchHistory history = new PitchHistory();
        history.addPitch(999, noteAt(69));
        history.addPitch(1_000, noteAt(67));
        history.addGap(3_000);
        history.addPitch(5_999, noteAt(69));

        List<PitchHistory.Sample> samples = history.snapshot(6_000);

        assertEquals(3, samples.size());
        assertEquals(1_000, samples.get(0).timestamp);
        assertEquals(3_000, samples.get(1).timestamp);
        assertEquals(5_999, samples.get(2).timestamp);
    }

    @Test
    public void inTuneThresholdIsInclusiveAndSilenceCreatesABreak() {
        PitchHistory history = new PitchHistory();
        history.addPitch(100, noteAt(68.97));
        history.addPitch(200, noteAt(67.03));
        history.addGap(300);
        history.addPitch(400, noteAt(69.04));

        List<PitchHistory.Sample> samples = history.snapshot(400);

        assertTrue(samples.get(0).inTune);
        assertTrue(samples.get(1).inTune);
        assertFalse(samples.get(2).hasPitch());
        assertFalse(samples.get(2).inTune);
        assertFalse(samples.get(3).inTune);
    }

    @Test
    public void inTuneNotesOccupyDistinctPositionsAcrossOctaves() {
        PitchHistory history = new PitchHistory();
        history.addPitch(100, noteAt(67)); // G4
        history.addPitch(200, noteAt(69)); // A4
        history.addPitch(300, noteAt(81)); // A5
        List<PitchHistory.Sample> samples = history.snapshot(300);
        PitchHistory.Range range = PitchHistory.Range.forSamples(samples);

        assertEquals("G4", PitchDetector.labelForMidi(67));
        assertEquals("A4", PitchDetector.labelForMidi(69));
        assertEquals("A5", PitchDetector.labelForMidi(81));
        assertTrue(range.positionOf(samples.get(0).pitch) < range.positionOf(samples.get(1).pitch));
        assertTrue(range.positionOf(samples.get(1).pitch) < range.positionOf(samples.get(2).pitch));
    }

    @Test
    public void pitchAndScaleStayStableAcrossNearestNoteBoundary() {
        PitchDetector.Note below = noteAt(71.498);
        PitchDetector.Note above = noteAt(71.502);
        assertEquals("B4", below.label);
        assertEquals("C5", above.label);
        assertEquals(0.004, above.pitch - below.pitch, 1e-9);

        PitchHistory history = new PitchHistory();
        history.addPitch(100, below);
        PitchHistory.Range initial = PitchHistory.Range.forSamples(history.snapshot(100));
        history.addPitch(5_101, above);
        PitchHistory.Range after = PitchHistory.Range.forSamples(history.snapshot(5_101));

        assertEquals(initial.low, after.low);
        assertEquals(initial.high, after.high);
    }

    @Test
    public void zoomExpandsAndContractsWithTheVisibleHistory() {
        PitchHistory history = new PitchHistory();
        history.addPitch(100, noteAt(55));
        PitchHistory.Range lowOnly = PitchHistory.Range.forSamples(history.snapshot(100));
        history.addPitch(4_000, noteAt(81));
        PitchHistory.Range both = PitchHistory.Range.forSamples(history.snapshot(5_100));
        PitchHistory.Range highOnly = PitchHistory.Range.forSamples(history.snapshot(5_101));

        assertEquals(0.5f, lowOnly.positionOf(55), 1e-6f);
        assertTrue(both.low < 55);
        assertTrue(both.high > 81);
        assertTrue(both.high - both.low > lowOnly.high - lowOnly.low);
        assertTrue(both.high - both.low > highOnly.high - highOnly.low);
        assertEquals(0.5f, highOnly.positionOf(81), 1e-6f);
        assertTrue(highOnly.high - highOnly.low >= 2);
    }

    @Test
    public void emptyAndGapOnlyHistoryUseTheSameUsableReferenceScale() {
        PitchHistory history = new PitchHistory();
        PitchHistory.Range empty = PitchHistory.Range.forSamples(history.snapshot(0));
        history.addGap(100);
        PitchHistory.Range gapOnly = PitchHistory.Range.forSamples(history.snapshot(100));

        assertEquals(0.5f, empty.positionOf(69), 1e-6f);
        assertTrue(empty.high - empty.low >= 2);
        assertEquals(empty.low, gapOnly.low);
        assertEquals(empty.high, gapOnly.high);
    }

    private static PitchDetector.Note noteAt(double pitch) {
        return PitchDetector.noteForFrequency(440 * Math.pow(2, (pitch - 69) / 12));
    }
}
