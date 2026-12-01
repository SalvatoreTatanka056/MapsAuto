package it.mapsauto.prototype;

import org.junit.Test;
import org.maplibre.android.geometry.LatLng;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;

public class RouteProgressTest {
    @Test
    public void projectsGpsPositionOntoRouteAndReturnsCumulativeDistance() {
        LatLng start = new LatLng(45.0, 9.0);
        LatLng corner = new LatLng(45.001, 9.0);
        LatLng end = new LatLng(45.001, 9.001);
        LatLng halfwayAlongSecondSegment = new LatLng(45.001, 9.0005);

        double progress = RouteProgress.nearestDistanceMeters(
                Arrays.asList(start, corner, end), halfwayAlongSecondSegment);

        double expected = RouteSimulation.distanceMeters(start, corner)
                + RouteSimulation.distanceMeters(corner, end) / 2.0;
        assertEquals(expected, progress, 1.0);
    }
}
