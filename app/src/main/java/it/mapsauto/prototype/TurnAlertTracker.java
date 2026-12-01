package it.mapsauto.prototype;

import java.util.ArrayList;
import java.util.List;

final class TurnAlertTracker {
    static final double ALERT_DISTANCE_METERS = 300.0;
    private final List<RouteManeuver> maneuvers;
    private int nextManeuver;

    TurnAlertTracker(List<RouteManeuver> maneuvers) {
        this.maneuvers = new ArrayList<>(maneuvers);
    }

    List<String> update(double progressMeters) {
        List<String> alerts = new ArrayList<>();
        while (nextManeuver < maneuvers.size()) {
            RouteManeuver maneuver = maneuvers.get(nextManeuver);
            double remainingMeters = maneuver.distanceAlongRouteMeters - progressMeters;
            if (remainingMeters > ALERT_DISTANCE_METERS) {
                break;
            }
            nextManeuver++;
            if (remainingMeters > 0.0) {
                alerts.add(maneuver.instruction);
            }
        }
        return alerts;
    }
}
