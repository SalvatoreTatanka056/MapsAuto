package it.mapsauto.prototype;

import org.maplibre.android.geometry.LatLng;

import java.util.List;

final class RouteProgress {
    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private RouteProgress() {
    }

    static double nearestDistanceMeters(List<LatLng> route, LatLng position) {
        if (route == null || route.size() < 2 || position == null) {
            return 0.0;
        }
        double latitudeScale = Math.toRadians(position.getLatitude());
        double cosineLatitude = Math.cos(latitudeScale);
        double positionX = Math.toRadians(position.getLongitude()) * cosineLatitude
                * EARTH_RADIUS_METERS;
        double positionY = latitudeScale * EARTH_RADIUS_METERS;
        double traveledMeters = 0.0;
        double nearestRouteDistance = 0.0;
        double nearestSquaredDistance = Double.POSITIVE_INFINITY;
        for (int i = 1; i < route.size(); i++) {
            LatLng start = route.get(i - 1);
            LatLng end = route.get(i);
            double startX = Math.toRadians(start.getLongitude()) * cosineLatitude
                    * EARTH_RADIUS_METERS;
            double startY = Math.toRadians(start.getLatitude()) * EARTH_RADIUS_METERS;
            double endX = Math.toRadians(end.getLongitude()) * cosineLatitude
                    * EARTH_RADIUS_METERS;
            double endY = Math.toRadians(end.getLatitude()) * EARTH_RADIUS_METERS;
            double segmentX = endX - startX;
            double segmentY = endY - startY;
            double segmentSquaredLength = segmentX * segmentX + segmentY * segmentY;
            double segmentLength = RouteSimulation.distanceMeters(start, end);
            if (segmentSquaredLength > 0.0) {
                double fraction = ((positionX - startX) * segmentX
                        + (positionY - startY) * segmentY) / segmentSquaredLength;
                fraction = Math.max(0.0, Math.min(1.0, fraction));
                double nearestX = startX + segmentX * fraction;
                double nearestY = startY + segmentY * fraction;
                double deltaX = positionX - nearestX;
                double deltaY = positionY - nearestY;
                double squaredDistance = deltaX * deltaX + deltaY * deltaY;
                if (squaredDistance < nearestSquaredDistance) {
                    nearestSquaredDistance = squaredDistance;
                    nearestRouteDistance = traveledMeters + segmentLength * fraction;
                }
            }
            traveledMeters += segmentLength;
        }
        return nearestRouteDistance;
    }
}
