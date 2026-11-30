package it.mapsauto.prototype;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GpsFixFreshnessTest {
    @Test
    public void acceptsRecentGpsFix() {
        assertTrue(GpsFixFreshness.isRecent(9_000L, 10_000L, 2_000L));
    }

    @Test
    public void rejectsOldGpsFix() {
        assertFalse(GpsFixFreshness.isRecent(1_000L, 10_000L, 2_000L));
    }

    @Test
    public void rejectsFutureOrMissingGpsFix() {
        assertFalse(GpsFixFreshness.isRecent(11_000L, 10_000L, 2_000L));
        assertFalse(GpsFixFreshness.isRecent(0L, 10_000L, 2_000L));
    }
}
