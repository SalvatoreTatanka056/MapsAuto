package it.mapsauto.prototype;

final class VehicleHeading {
    private VehicleHeading() {
    }

    static boolean hasUsableBearing(boolean hasBearing, float bearingDegrees) {
        return hasBearing && Float.isFinite(bearingDegrees);
    }

    static float resolve(boolean hasBearing, float bearingDegrees, float previousHeadingDegrees) {
        float heading = hasBearing && Float.isFinite(bearingDegrees)
                ? bearingDegrees
                : previousHeadingDegrees;
        if (!Float.isFinite(heading)) {
            return 0.0f;
        }
        return ((heading % 360.0f) + 360.0f) % 360.0f;
    }
}
