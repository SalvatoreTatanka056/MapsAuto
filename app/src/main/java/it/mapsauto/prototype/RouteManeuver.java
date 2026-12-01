package it.mapsauto.prototype;

import org.json.JSONObject;

import java.util.List;

final class RouteManeuver {
    final double distanceAlongRouteMeters;
    final String instruction;

    private RouteManeuver(double distanceAlongRouteMeters, String instruction) {
        this.distanceAlongRouteMeters = distanceAlongRouteMeters;
        this.instruction = instruction;
    }

    static void addIfSupported(JSONObject maneuver, double distanceAlongRouteMeters,
            List<RouteManeuver> output) {
        String type = maneuver.optString("type");
        String modifier = maneuver.optString("modifier");
        if ("roundabout".equals(type) || "rotary".equals(type)) {
            int exit = maneuver.optInt("exit", -1);
            if (exit < 1 || !Double.isFinite(distanceAlongRouteMeters)
                    || distanceAlongRouteMeters < 0.0) {
                return;
            }
            output.add(new RouteManeuver(distanceAlongRouteMeters,
                    "Alla rotonda, prendi la " + exit + "ª uscita."));
            return;
        }
        if (!"turn".equals(type) && !"end of road".equals(type)
                && !"continue".equals(type) && !"fork".equals(type)) {
            return;
        }
        String direction;
        switch (modifier) {
            case "left":
                direction = "a sinistra";
                break;
            case "right":
                direction = "a destra";
                break;
            case "slight left":
                direction = "leggermente a sinistra";
                break;
            case "slight right":
                direction = "leggermente a destra";
                break;
            case "sharp left":
                direction = "decisamente a sinistra";
                break;
            case "sharp right":
                direction = "decisamente a destra";
                break;
            case "uturn":
                direction = "inverti la marcia";
                break;
            default:
                return;
        }
        if ("depart".equals(type) || "arrive".equals(type) || type.isEmpty()
                || !Double.isFinite(distanceAlongRouteMeters)
                || distanceAlongRouteMeters < 0.0) {
            return;
        }
        String verb = "fork".equals(type) ? "prendi la diramazione "
                : "svolta ";
        String action = "uturn".equals(modifier) ? "inverti la marcia"
                : verb + direction;
        output.add(new RouteManeuver(distanceAlongRouteMeters,
                Character.toUpperCase(action.charAt(0)) + action.substring(1) + "."));
    }
}
