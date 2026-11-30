package it.mapsauto.prototype;

import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.geometry.LatLng;

final class NavigationCamera {
    static final double FOLLOW_TILT_DEGREES = 55.0;
    static final double FOLLOW_ZOOM = 17.0;

    private NavigationCamera() {
    }

    static CameraPosition following(LatLng target, float bearingDegrees) {
        return new CameraPosition.Builder()
                .target(target)
                .zoom(FOLLOW_ZOOM)
                .tilt(FOLLOW_TILT_DEGREES)
                .bearing(normalizeBearing(bearingDegrees))
                .build();
    }

    static CameraPosition overview(LatLng target, double zoom) {
        return new CameraPosition.Builder()
                .target(target)
                .zoom(zoom)
                .tilt(0.0)
                .bearing(0.0)
                .build();
    }

    private static double normalizeBearing(float bearingDegrees) {
        if (!Float.isFinite(bearingDegrees)) {
            return 0.0;
        }
        return ((bearingDegrees % 360.0) + 360.0) % 360.0;
    }
}
