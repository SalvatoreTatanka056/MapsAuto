package it.mapsauto.prototype;

import org.junit.Test;
import org.maplibre.android.geometry.LatLng;

import java.io.IOException;
import java.util.List;

import static org.junit.Assert.assertEquals;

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
                        + "?overview=full&geometries=geojson&steps=false",
                url
        );
    }

    @Test
    public void parseRouteConvertsGeoJsonLongitudeLatitudeToLatLng() throws IOException {
        String response = "{\"code\":\"Ok\",\"routes\":[{\"geometry\":{"
                + "\"type\":\"LineString\",\"coordinates\":[[9.19,45.46],[7.68,45.07]]}}]}";

        List<LatLng> points = RouteClient.parseRoute(response);

        assertEquals(2, points.size());
        assertEquals(45.46, points.get(0).getLatitude(), 0.000001);
        assertEquals(9.19, points.get(0).getLongitude(), 0.000001);
        assertEquals(45.07, points.get(1).getLatitude(), 0.000001);
        assertEquals(7.68, points.get(1).getLongitude(), 0.000001);
    }

    @Test(expected = IOException.class)
    public void parseRouteRejectsCoordinatesOutsideValidRange() throws IOException {
        RouteClient.parseRoute("{\"code\":\"Ok\",\"routes\":[{\"geometry\":{"
                + "\"coordinates\":[[200,45],[8,46]]}}]}");
    }
}
