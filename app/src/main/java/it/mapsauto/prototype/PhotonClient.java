package it.mapsauto.prototype;

import android.os.CancellationSignal;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.maplibre.android.geometry.LatLng;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class PhotonClient {
    static final String BASE_URL = "https://photon.komoot.io/api/";
    private static final int RESULT_LIMIT = 5;
    private static final long MIN_REQUEST_INTERVAL_MS = 1_000L;
    private static final Object RATE_LIMIT_LOCK = new Object();
    private static long lastRequestStartedAt;

    private PhotonClient() {
    }

    static final class Suggestion {
        final String label;
        final LatLng location;

        Suggestion(String label, LatLng location) {
            this.label = label;
            this.location = location;
        }
    }

    static String buildSearchUrl(String query) throws IOException {
        if (query == null || query.trim().length() < 3) {
            throw new IOException("Digita almeno 3 caratteri per cercare città e vie.");
        }
        return BASE_URL + "?q="
                + URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
                + "&limit=" + RESULT_LIMIT;
    }

    static List<Suggestion> fetchSuggestions(String query, String userAgent,
                                             CancellationSignal cancellationSignal)
            throws IOException {
        String requestUrl = buildSearchUrl(query);
        waitForRateLimit(cancellationSignal);
        checkCanceled(cancellationSignal);

        HttpURLConnection connection = (HttpURLConnection) new URL(requestUrl).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(5_000);
        connection.setReadTimeout(7_000);
        connection.setRequestProperty("User-Agent", userAgent);
        connection.setRequestProperty("Accept", "application/geo+json, application/json");
        cancellationSignal.setOnCancelListener(connection::disconnect);
        try {
            checkCanceled(cancellationSignal);
            int responseCode = connection.getResponseCode();
            if (responseCode < 200 || responseCode >= 300) {
                throw new IOException("Suggerimenti non disponibili (HTTP "
                        + responseCode + ").");
            }
            try (InputStream input = connection.getInputStream()) {
                String response = readResponse(input);
                checkCanceled(cancellationSignal);
                return parseSuggestions(response);
            }
        } finally {
            cancellationSignal.setOnCancelListener(null);
            connection.disconnect();
        }
    }

    static List<Suggestion> parseSuggestions(String response) throws IOException {
        try {
            JSONObject collection = new JSONObject(response);
            JSONArray features = collection.getJSONArray("features");
            List<Suggestion> suggestions = new ArrayList<>();
            for (int index = 0; index < features.length(); index++) {
                JSONObject feature = features.getJSONObject(index);
                JSONArray coordinates = feature.getJSONObject("geometry")
                        .getJSONArray("coordinates");
                if (coordinates.length() < 2) {
                    continue;
                }
                double longitude = coordinates.getDouble(0);
                double latitude = coordinates.getDouble(1);
                if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                        || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
                    continue;
                }
                String label = buildLabel(feature.getJSONObject("properties"));
                if (!label.isEmpty()) {
                    suggestions.add(new Suggestion(label, new LatLng(latitude, longitude)));
                }
            }
            return suggestions;
        } catch (JSONException exception) {
            throw new IOException("Risposta dei suggerimenti non valida.", exception);
        }
    }

    private static String buildLabel(JSONObject properties) {
        List<String> parts = new ArrayList<>();
        String street = value(properties, "street");
        String houseNumber = value(properties, "housenumber");
        String streetLine = street;
        if (!houseNumber.isEmpty()) {
            streetLine = street.isEmpty() ? houseNumber : street + " " + houseNumber;
        }
        addDistinct(parts, streetLine);
        if (streetLine.isEmpty()) {
            addDistinct(parts, value(properties, "name"));
        }
        addDistinct(parts, value(properties, "postcode"));
        String locality = firstValue(properties, "city", "town", "village",
                "municipality", "county");
        if (locality.isEmpty()) {
            locality = value(properties, "state");
        }
        addDistinct(parts, locality);
        addDistinct(parts, value(properties, "country"));
        return String.join(", ", parts);
    }

    private static String firstValue(JSONObject properties, String... keys) {
        for (String key : keys) {
            String result = value(properties, key);
            if (!result.isEmpty()) {
                return result;
            }
        }
        return "";
    }

    private static String value(JSONObject properties, String key) {
        return properties.optString(key, "").trim();
    }

    private static void addDistinct(List<String> parts, String value) {
        if (value.isEmpty()) {
            return;
        }
        for (String part : parts) {
            if (part.equalsIgnoreCase(value)) {
                return;
            }
        }
        parts.add(value);
    }

    private static void waitForRateLimit(CancellationSignal cancellationSignal)
            throws IOException {
        synchronized (RATE_LIMIT_LOCK) {
            long waitTime = MIN_REQUEST_INTERVAL_MS
                    - (System.currentTimeMillis() - lastRequestStartedAt);
            while (waitTime > 0) {
                checkCanceled(cancellationSignal);
                try {
                    Thread.sleep(Math.min(waitTime, 100L));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Ricerca suggerimenti annullata.", exception);
                }
                waitTime = MIN_REQUEST_INTERVAL_MS
                        - (System.currentTimeMillis() - lastRequestStartedAt);
            }
            checkCanceled(cancellationSignal);
            lastRequestStartedAt = System.currentTimeMillis();
        }
    }

    private static void checkCanceled(CancellationSignal cancellationSignal) throws IOException {
        if (cancellationSignal.isCanceled() || Thread.currentThread().isInterrupted()) {
            throw new IOException("Ricerca suggerimenti annullata.");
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
