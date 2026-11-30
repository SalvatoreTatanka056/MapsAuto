package it.mapsauto.prototype;

import org.junit.Test;
import org.maplibre.android.geometry.LatLng;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class RouteSimulationTest {
    @Test
    public void samplesPositionAndHeadingAlongRoute() {
        List<LatLng> route = Arrays.asList(
                new LatLng(0.0, 0.0),
                new LatLng(0.0, 0.01)
        );
        double halfDistance = RouteSimulation.totalDistanceMeters(route) / 2.0;

        RouteSimulation.Sample sample = RouteSimulation.sample(route, halfDistance);

        assertEquals(0.0, sample.point.getLatitude(), 0.000001);
        assertEquals(0.005, sample.point.getLongitude(), 0.000001);
        assertEquals(90.0, sample.bearingDegrees, 0.001);
    }

    @Test
    public void sampleClampsToRouteEnd() {
        List<LatLng> route = Arrays.asList(
                new LatLng(0.0, 0.0),
                new LatLng(0.01, 0.0)
        );

        RouteSimulation.Sample sample = RouteSimulation.sample(route, Double.MAX_VALUE);

        assertEquals(0.01, sample.point.getLatitude(), 0.000001);
        assertEquals(0.0, sample.point.getLongitude(), 0.000001);
        assertTrue(sample.bearingDegrees >= 0.0f && sample.bearingDegrees < 360.0f);
    }
}
