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
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

final class NominatimClient {
    static final String BASE_URL = "https://nominatim.openstreetmap.org/search";
    static final String REVERSE_URL = "https://nominatim.openstreetmap.org/reverse";
    private static final long MIN_REQUEST_INTERVAL_MS = 1_000L;
    private static final Object RATE_LIMIT_LOCK = new Object();
    private static long lastRequestStartedAt;

    private NominatimClient() {
    }

    static String buildSearchUrl(String query) throws IOException {
        if (query == null || query.trim().isEmpty()) {
            throw new IOException("Inserisci un indirizzo o un luogo da cercare.");
        }
        return BASE_URL + "?format=jsonv2&limit=1&q="
                + URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name());
    }

    static LatLng fetchPlace(String query, String userAgent) throws IOException {
        String requestUrl = buildSearchUrl(query);
        waitForRateLimit();

        HttpURLConnection connection = (HttpURLConnection) new URL(requestUrl).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(15_000);
        connection.setRequestProperty("User-Agent", userAgent);
        connection.setRequestProperty("Accept", "application/json");
        try {
            int responseCode = connection.getResponseCode();
            if (responseCode < 200 || responseCode >= 300) {
                throw new IOException("Ricerca indirizzi non disponibile (HTTP "
                        + responseCode + ").");
            }
            try (InputStream input = connection.getInputStream()) {
                return parsePlace(readResponse(input));
            }
        } finally {
            connection.disconnect();
        }
    }

    static String buildReverseUrl(LatLng location) throws IOException {
        if (location == null || !Double.isFinite(location.getLatitude())
                || !Double.isFinite(location.getLongitude())
                || Math.abs(location.getLatitude()) > 90
                || Math.abs(location.getLongitude()) > 180) {
            throw new IOException("Posizione GPS non valida per cercare l'indirizzo.");
        }
        return REVERSE_URL + "?format=jsonv2&lat=" + location.getLatitude()
                + "&lon=" + location.getLongitude();
    }

    static String fetchAddress(LatLng location, String userAgent) throws IOException {
        String requestUrl = buildReverseUrl(location);
        waitForRateLimit();

        HttpURLConnection connection = (HttpURLConnection) new URL(requestUrl).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(15_000);
        connection.setRequestProperty("User-Agent", userAgent);
        connection.setRequestProperty("Accept", "application/json");
        try {
            int responseCode = connection.getResponseCode();
            if (responseCode < 200 || responseCode >= 300) {
                throw new IOException("Indirizzo della posizione non disponibile (HTTP "
                        + responseCode + ").");
            }
            try (InputStream input = connection.getInputStream()) {
                return parseAddress(readResponse(input));
            }
        } finally {
            connection.disconnect();
        }
    }

    static String parseAddress(String response) throws IOException {
        try {
            String address = new JSONObject(response).optString("display_name", "").trim();
            if (address.isEmpty()) {
                throw new IOException("Nessun indirizzo trovato per la posizione GPS.");
            }
            return address;
        } catch (JSONException exception) {
            throw new IOException("Risposta dell'indirizzo GPS non valida.", exception);
        }
    }

    static LatLng parsePlace(String response) throws IOException {
        try {
            JSONArray results = new JSONArray(response);
            if (results.length() == 0) {
                throw new IOException("Nessun risultato trovato per l'indirizzo inserito.");
            }
            JSONObject result = results.getJSONObject(0);
            double latitude = Double.parseDouble(result.getString("lat"));
            double longitude = Double.parseDouble(result.getString("lon"));
            if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                    || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
                throw new IOException("Il risultato dell'indirizzo ha coordinate non valide.");
            }
            return new LatLng(latitude, longitude);
        } catch (JSONException | NumberFormatException exception) {
            throw new IOException("Risposta della ricerca indirizzi non valida.", exception);
        }
    }

    private static void waitForRateLimit() throws IOException {
        synchronized (RATE_LIMIT_LOCK) {
            long elapsed = System.currentTimeMillis() - lastRequestStartedAt;
            long waitTime = MIN_REQUEST_INTERVAL_MS - elapsed;
            if (waitTime > 0) {
                try {
                    Thread.sleep(waitTime);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Ricerca indirizzi interrotta.", exception);
                }
            }
            lastRequestStartedAt = System.currentTimeMillis();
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
