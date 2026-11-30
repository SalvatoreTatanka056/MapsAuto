package it.mapsauto.prototype;

import org.maplibre.android.geometry.LatLng;

import java.util.List;

final class RouteSimulation {
    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private RouteSimulation() {
    }

    static double totalDistanceMeters(List<LatLng> points) {
        if (points == null || points.size() < 2) {
            return 0.0;
        }
        double total = 0.0;
        for (int i = 1; i < points.size(); i++) {
            total += distanceMeters(points.get(i - 1), points.get(i));
        }
        return total;
    }

    static Sample sample(List<LatLng> points, double distanceMeters) {
        if (points == null || points.size() < 2) {
            throw new IllegalArgumentException("Un percorso richiede almeno due punti.");
        }
        double totalDistance = totalDistanceMeters(points);
        if (totalDistance <= 0.0) {
            throw new IllegalArgumentException("Il percorso non ha lunghezza.");
        }

        double remainingDistance = Math.max(0.0, Math.min(distanceMeters, totalDistance));
        for (int i = 1; i < points.size(); i++) {
            LatLng start = points.get(i - 1);
            LatLng end = points.get(i);
            double segmentLength = distanceMeters(start, end);
            if (segmentLength <= 0.0) {
                continue;
            }
            if (remainingDistance <= segmentLength || i == points.size() - 1) {
                double fraction = Math.min(1.0, remainingDistance / segmentLength);
                LatLng point = new LatLng(
                        start.getLatitude()
                                + (end.getLatitude() - start.getLatitude()) * fraction,
                        start.getLongitude()
                                + (end.getLongitude() - start.getLongitude()) * fraction
                );
                return new Sample(point, bearingDegrees(start, end), totalDistance);
            }
            remainingDistance -= segmentLength;
        }
        LatLng last = points.get(points.size() - 1);
        LatLng previous = points.get(points.size() - 2);
        return new Sample(last, bearingDegrees(previous, last), totalDistance);
    }

    private static double distanceMeters(LatLng first, LatLng second) {
        double firstLatitude = Math.toRadians(first.getLatitude());
        double secondLatitude = Math.toRadians(second.getLatitude());
        double latitudeDelta = secondLatitude - firstLatitude;
        double longitudeDelta = Math.toRadians(second.getLongitude() - first.getLongitude());
        double haversine = Math.sin(latitudeDelta / 2.0) * Math.sin(latitudeDelta / 2.0)
                + Math.cos(firstLatitude) * Math.cos(secondLatitude)
                * Math.sin(longitudeDelta / 2.0) * Math.sin(longitudeDelta / 2.0);
        return 2.0 * EARTH_RADIUS_METERS
                * Math.atan2(Math.sqrt(haversine), Math.sqrt(1.0 - haversine));
    }

    private static float bearingDegrees(LatLng start, LatLng end) {
        double startLatitude = Math.toRadians(start.getLatitude());
        double endLatitude = Math.toRadians(end.getLatitude());
        double longitudeDelta = Math.toRadians(end.getLongitude() - start.getLongitude());
        double y = Math.sin(longitudeDelta) * Math.cos(endLatitude);
        double x = Math.cos(startLatitude) * Math.sin(endLatitude)
                - Math.sin(startLatitude) * Math.cos(endLatitude) * Math.cos(longitudeDelta);
        double bearing = Math.toDegrees(Math.atan2(y, x));
        return (float) ((bearing + 360.0) % 360.0);
    }

    static final class Sample {
        final LatLng point;
        final float bearingDegrees;
        final double totalDistanceMeters;

        Sample(LatLng point, float bearingDegrees, double totalDistanceMeters) {
            this.point = point;
            this.bearingDegrees = bearingDegrees;
            this.totalDistanceMeters = totalDistanceMeters;
        }
    }
}
