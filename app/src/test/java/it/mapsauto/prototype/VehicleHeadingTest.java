package it.mapsauto.prototype;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VehicleHeadingTest {
    @Test
    public void acceptsOnlyFiniteBearingWhenLocationHasDirection() {
        assertTrue(VehicleHeading.hasUsableBearing(true, 90.0f));
        assertFalse(VehicleHeading.hasUsableBearing(false, 90.0f));
        assertFalse(VehicleHeading.hasUsableBearing(true, Float.NaN));
        assertFalse(VehicleHeading.hasUsableBearing(true, Float.POSITIVE_INFINITY));
    }

    @Test
    public void normalizesGpsDirectionIntoMapRotationRange() {
        assertEquals(90.0f, VehicleHeading.resolve(true, 450.0f, 0.0f), 0.001f);
        assertEquals(350.0f, VehicleHeading.resolve(true, -10.0f, 0.0f), 0.001f);
    }

    @Test
    public void retainsLastValidDirectionWhenGpsDirectionIsMissing() {
        assertEquals(123.0f, VehicleHeading.resolve(false, 0.0f, 123.0f), 0.001f);
        assertEquals(0.0f, VehicleHeading.resolve(false, Float.NaN, Float.NaN), 0.001f);
    }
}
