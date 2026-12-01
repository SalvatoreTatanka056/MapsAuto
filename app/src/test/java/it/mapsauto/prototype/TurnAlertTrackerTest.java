package it.mapsauto.prototype;

import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TurnAlertTrackerTest {
    @Test
    public void alertsOnceWhenTurnEntersThreeHundredMeterWindow() throws Exception {
        List<RouteManeuver> maneuvers = new ArrayList<>();
        RouteManeuver.addIfSupported(
                new JSONObject("{\"type\":\"turn\",\"modifier\":\"left\"}"),
                500.0, maneuvers);
        TurnAlertTracker tracker = new TurnAlertTracker(maneuvers);

        assertTrue(tracker.update(199.0).isEmpty());
        List<String> alert = tracker.update(200.0);
        assertEquals(1, alert.size());
        assertEquals("Svolta a sinistra.", alert.get(0));
        assertTrue(tracker.update(250.0).isEmpty());
        assertTrue(tracker.update(500.0).isEmpty());
    }

    @Test
    public void doesNotInventAlertForStraightOrUnknownModifiers() throws Exception {
        assertUnsupported("{\"type\":\"continue\",\"modifier\":\"straight\"}");
        assertUnsupported("{\"type\":\"turn\",\"modifier\":\"unknown\"}");
        assertUnsupported("{\"type\":\"new name\",\"modifier\":\"right\"}");
    }

    @Test
    public void roundaboutAlertUsesOnlyAnExplicitOsrmExitNumber() throws Exception {
        List<RouteManeuver> maneuvers = new ArrayList<>();
        RouteManeuver.addIfSupported(
                new JSONObject("{\"type\":\"roundabout\",\"modifier\":\"right\","
                        + "\"exit\":2}"), 450.0, maneuvers);
        assertEquals("Alla rotonda, prendi la 2ª uscita.",
                maneuvers.get(0).instruction);
        assertUnsupported("{\"type\":\"roundabout\",\"modifier\":\"right\"}");
    }

    private void assertUnsupported(String maneuverJson) throws Exception {
        List<RouteManeuver> maneuvers = new ArrayList<>();
        RouteManeuver.addIfSupported(new JSONObject(maneuverJson), 100.0, maneuvers);
        assertTrue(maneuvers.isEmpty());
    }
}
