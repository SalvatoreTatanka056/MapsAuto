package it.mapsauto.prototype;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.maplibre.android.geometry.LatLng;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class RouteClient {
    static final String BASE_URL = "https://router.project-osrm.org";

    private RouteClient() {
    }

    static String buildUrl(LatLng origin, LatLng destination) {
        return String.format(
                Locale.US,
                BASE_URL + "/route/v1/driving/%.6f,%.6f;%.6f,%.6f"
                        + "?overview=full&geometries=geojson&steps=true",
                origin.getLongitude(),
                origin.getLatitude(),
                destination.getLongitude(),
                destination.getLatitude()
        );
    }

    static RouteData fetchRoute(LatLng origin, LatLng destination, String userAgent)
            throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(buildUrl(origin, destination))
                .openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(15_000);
        connection.setRequestProperty("User-Agent", userAgent);
        connection.setRequestProperty("Accept", "application/json");

        try {
            int responseCode = connection.getResponseCode();
            if (responseCode < 200 || responseCode >= 300) {
                throw new IOException("Servizio di percorso non disponibile (HTTP "
                        + responseCode + ").");
            }
            try (InputStream input = connection.getInputStream()) {
                return parseRouteData(readResponse(input));
            }
        } finally {
            connection.disconnect();
        }
    }

    static List<LatLng> parseRoute(String response) throws IOException {
        return parseRouteData(response).points;
    }

    static RouteData parseRouteData(String response) throws IOException {
        try {
            JSONObject root = new JSONObject(response);
            if (!"Ok".equals(root.optString("code"))) {
                throw new IOException("Nessun percorso trovato dal servizio OSRM.");
            }

            JSONArray routes = root.getJSONArray("routes");
            if (routes.length() == 0) {
                throw new IOException("Il servizio OSRM non ha restituito un percorso.");
            }
            JSONObject geometry = routes.getJSONObject(0).getJSONObject("geometry");
            JSONArray coordinates = geometry.getJSONArray("coordinates");
            if (coordinates.length() < 2) {
                throw new IOException("Il percorso restituito non contiene abbastanza punti.");
            }

            List<LatLng> points = new ArrayList<>(coordinates.length());
            for (int i = 0; i < coordinates.length(); i++) {
                JSONArray coordinate = coordinates.getJSONArray(i);
                if (coordinate.length() < 2) {
                    throw new IOException("Coordinate del percorso non valide.");
                }
                double longitude = coordinate.getDouble(0);
                double latitude = coordinate.getDouble(1);
                if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                        || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
                    throw new IOException("Coordinate del percorso fuori intervallo.");
                }
                points.add(new LatLng(latitude, longitude));
            }

            List<RouteManeuver> maneuvers = new ArrayList<>();
            double distanceAlongRoute = 0.0;
            JSONArray legs = routes.getJSONObject(0).optJSONArray("legs");
            if (legs != null && legs.length() > 0) {
                JSONArray steps = legs.getJSONObject(0).optJSONArray("steps");
                if (steps != null) {
                    for (int i = 0; i < steps.length(); i++) {
                        JSONObject step = steps.getJSONObject(i);
                        JSONObject maneuver = step.optJSONObject("maneuver");
                        if (maneuver != null) {
                            RouteManeuver.addIfSupported(
                                    maneuver, distanceAlongRoute, maneuvers);
                        }
                        double stepDistance = step.optDouble("distance", Double.NaN);
                        if (!Double.isFinite(stepDistance) || stepDistance < 0.0) {
                            throw new IOException("Distanza manovra OSRM non valida.");
                        }
                        distanceAlongRoute += stepDistance;
                    }
                }
            }
            return new RouteData(points, maneuvers);
        } catch (JSONException exception) {
            throw new IOException("Risposta del servizio OSRM non valida.", exception);
        }
    }

    static final class RouteData {
        final List<LatLng> points;
        final List<RouteManeuver> maneuvers;

        RouteData(List<LatLng> points, List<RouteManeuver> maneuvers) {
            this.points = points;
            this.maneuvers = maneuvers;
        }
    }

    private static String readResponse(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = input.read(buffer)) != -1) {
            output.write(buffer, 0, count);
        }
        return output.toString(StandardCharsets.UTF_8.name());
    }
}
