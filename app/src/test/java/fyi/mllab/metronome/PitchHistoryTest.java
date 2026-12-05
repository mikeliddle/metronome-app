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
        history.add(999, 0);
        history.add(1_000, 2);
        history.add(3_000, -7);
        history.add(5_999, 4);

        List<PitchHistory.Sample> samples = history.snapshot(6_000);

        assertEquals(3, samples.size());
        assertEquals(1_000, samples.get(0).timestamp);
        assertEquals(3_000, samples.get(1).timestamp);
        assertEquals(5_999, samples.get(2).timestamp);
    }

    @Test
    public void inTuneThresholdIsInclusiveAndSilenceCreatesABreak() {
        PitchHistory history = new PitchHistory();
        history.add(100, -3);
        history.add(200, 3);
        history.add(300, Float.NaN);
        history.add(400, 4);

        List<PitchHistory.Sample> samples = history.snapshot(400);

        assertTrue(samples.get(0).isInTune());
        assertTrue(samples.get(1).isInTune());
        assertFalse(samples.get(2).hasPitch);
        assertFalse(samples.get(2).isInTune());
        assertFalse(samples.get(3).isInTune());
    }
}
