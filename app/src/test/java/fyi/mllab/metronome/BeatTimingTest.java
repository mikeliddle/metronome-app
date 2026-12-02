package fyi.mllab.metronome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BeatTimingTest {
    @Test
    public void tapTempoAveragesAndForgetsOldIntervals() {
        var taps = new BeatTiming.Taps();
        assertTrue(taps.record(0).isEmpty());
        assertEquals(120, taps.record(500).orElseThrow());
        assertEquals(133, taps.record(900).orElseThrow());
        taps.record(1_300);
        taps.record(1_700);
        assertEquals(150, taps.record(2_100).orElseThrow());
    }

    @Test
    public void tapTempoRejectsBounceResetsAfterPausesAndClamps() {
        var taps = new BeatTiming.Taps();
        assertTrue(taps.record(0).isEmpty());
        assertTrue(taps.record(70).isEmpty());
        assertEquals(120, taps.record(500).orElseThrow());
        assertTrue(taps.record(3_001).isEmpty());
        assertEquals(30, taps.record(5_401).orElseThrow());
        taps.reset();
        assertTrue(taps.record(6_000).isEmpty());
        assertEquals(300, taps.record(6_150).orElseThrow());
    }

    @Test
    public void tempoPeriodAndDeadlinesRetainPhaseWithoutCatchUp() {
        assertFalse(BeatTiming.validTempo(29));
        assertTrue(BeatTiming.validTempo(30));
        assertTrue(BeatTiming.validTempo(300));
        assertFalse(BeatTiming.validTempo(301));
        assertEquals(200_000_000L, BeatTiming.periodNanos(300));
        assertEquals(333_333_333L, BeatTiming.periodNanos(180));
        assertEquals(500, BeatTiming.nextDeadline(0, 12, 500));
        assertEquals(1_000, BeatTiming.nextDeadline(0, 420, 500));
        assertEquals(2_500, BeatTiming.nextDeadline(0, 2_230, 500));
        assertEquals(3_000, BeatTiming.nextDeadline(0, 2_280, 500));
    }

    @Test
    public void flashGateCountsAcrossTempoChangesRapidRestartsAndWindowBoundary() {
        var gate = new BeatTiming.FlashGate();
        assertTrue(gate.allow(120, 10));
        assertTrue(gate.allow(179, 11));
        assertTrue(gate.allow(30, 12));
        assertFalse(gate.allow(30, 13));
        assertFalse(gate.allow(120, 1_010));
        assertFalse(gate.allow(120, 1_059));
        assertFalse(gate.allow(181, 1_060));
        assertTrue(gate.allow(180, 1_060));
        assertFalse(gate.allow(180, 1_060));
        assertTrue(gate.allow(180, 1_061));
    }
}
