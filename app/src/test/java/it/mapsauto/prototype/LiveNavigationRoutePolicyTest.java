package it.mapsauto.prototype;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LiveNavigationRoutePolicyTest {
    @Test
    public void liveNavigationUsesGpsForManualOriginRoutes() {
        assertTrue(LiveNavigationRoutePolicy.shouldCalculateFromGps(true, true));
    }

    @Test
    public void liveNavigationCalculatesWhenNoRouteExistsYet() {
        assertTrue(LiveNavigationRoutePolicy.shouldCalculateFromGps(false, false));
    }

    @Test
    public void liveNavigationKeepsExistingGpsRouteWithoutAutoRerouting() {
        assertFalse(LiveNavigationRoutePolicy.shouldCalculateFromGps(true, false));
    }
}
