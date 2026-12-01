package it.mapsauto.prototype;

import org.junit.Test;
import org.maplibre.android.geometry.LatLng;

import java.io.IOException;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class RouteClientTest {
    @Test
    public void buildUrlUsesLongitudeBeforeLatitude() {
        String url = RouteClient.buildUrl(
                new LatLng(45.4642, 9.1900),
                new LatLng(45.0703, 7.6869)
        );

        assertEquals(
                "https://router.project-osrm.org/route/v1/driving/"
                        + "9.190000,45.464200;7.686900,45.070300"
                        + "?overview=full&geometries=geojson&steps=true",
                url
        );
    }

    @Test
    public void parseRouteConvertsGeoJsonLongitudeLatitudeToLatLng() throws IOException {
        String response = "{\"code\":\"Ok\",\"routes\":[{\"geometry\":{"
                + "\"type\":\"LineString\",\"coordinates\":[[9.19,45.46],[7.68,45.07]]},"
                + "\"legs\":[{\"steps\":[]}]}]}";

        List<LatLng> points = RouteClient.parseRoute(response);

        assertEquals(2, points.size());
        assertEquals(45.46, points.get(0).getLatitude(), 0.000001);
        assertEquals(9.19, points.get(0).getLongitude(), 0.000001);
        assertEquals(45.07, points.get(1).getLatitude(), 0.000001);
        assertEquals(7.68, points.get(1).getLongitude(), 0.000001);
        assertTrue(RouteClient.parseRouteData(response).maneuvers.isEmpty());
    }

    @Test
    public void parseRouteDataExtractsExplicitTurnManeuversAndCumulativeDistance()
            throws IOException {
        String response = "{\"code\":\"Ok\",\"routes\":[{\"geometry\":{"
                + "\"type\":\"LineString\",\"coordinates\":[[9.19,45.46],[9.20,45.47]]},"
                + "\"legs\":[{\"steps\":["
                + "{\"distance\":120,\"maneuver\":{\"type\":\"depart\","
                + "\"modifier\":\"straight\"}},"
                + "{\"distance\":80,\"maneuver\":{\"type\":\"turn\","
                + "\"modifier\":\"right\"}},"
                + "{\"distance\":40,\"maneuver\":{\"type\":\"new name\","
                + "\"modifier\":\"straight\"}},"
                + "{\"distance\":0,\"maneuver\":{\"type\":\"arrive\","
                + "\"modifier\":\"left\"}}]}]}]}";

        RouteClient.RouteData route = RouteClient.parseRouteData(response);

        assertEquals(2, route.points.size());
        assertEquals(1, route.maneuvers.size());
        assertEquals(120.0, route.maneuvers.get(0).distanceAlongRouteMeters, 0.0);
        assertEquals("Svolta a destra.",
                route.maneuvers.get(0).instruction);
    }

    @Test(expected = IOException.class)
    public void parseRouteRejectsCoordinatesOutsideValidRange() throws IOException {
        RouteClient.parseRoute("{\"code\":\"Ok\",\"routes\":[{\"geometry\":{"
                + "\"coordinates\":[[200,45],[8,46]]}}]}");
    }
}
