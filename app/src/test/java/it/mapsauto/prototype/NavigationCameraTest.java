package it.mapsauto.prototype;

import org.junit.Test;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.geometry.LatLng;

import static org.junit.Assert.assertEquals;

public class NavigationCameraTest {
    @Test
    public void followingCameraHasPerspectiveAndFollowsRouteHeading() {
        LatLng target = new LatLng(45.46, 9.19);

        CameraPosition camera = NavigationCamera.following(target, 450.0f);

        assertEquals(target.getLatitude(), camera.target.getLatitude(), 0.000001);
        assertEquals(target.getLongitude(), camera.target.getLongitude(), 0.000001);
        assertEquals(55.0, camera.tilt, 0.001);
        assertEquals(90.0, camera.bearing, 0.001);
        assertEquals(17.0, camera.zoom, 0.001);
    }

    @Test
    public void overviewCameraStaysNorthUpAndTopDown() {
        CameraPosition camera = NavigationCamera.overview(new LatLng(45.46, 9.19), 13.0);

        assertEquals(0.0, camera.tilt, 0.001);
        assertEquals(0.0, camera.bearing, 0.001);
        assertEquals(13.0, camera.zoom, 0.001);
    }
}
