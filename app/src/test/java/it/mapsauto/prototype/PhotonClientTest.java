package it.mapsauto.prototype;

import org.junit.Test;
import org.maplibre.android.geometry.LatLng;

import java.io.IOException;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class PhotonClientTest {
    @Test
    public void buildSearchUrlEncodesQueryAndLimitsResults() throws IOException {
        assertEquals(
                "https://photon.komoot.io/api/?q=Via+Roma%2C+Milano&limit=5",
                PhotonClient.buildSearchUrl(" Via Roma, Milano ")
        );
    }

    @Test(expected = IOException.class)
    public void buildSearchUrlRejectsQueriesShorterThanThreeCharacters() throws IOException {
        PhotonClient.buildSearchUrl("Mi");
    }

    @Test
    public void parseSuggestionsBuildsAddressLabelAndReadsGeoJsonCoordinates()
            throws IOException {
        List<PhotonClient.Suggestion> suggestions = PhotonClient.parseSuggestions(
                "{\"features\":[{\"geometry\":{\"coordinates\":[9.19,45.46]},"
                        + "\"properties\":{\"street\":\"Via Roma\","
                        + "\"housenumber\":\"10\",\"postcode\":\"20121\","
                        + "\"city\":\"Milano\",\"country\":\"Italia\"}}]}"
        );

        assertEquals(1, suggestions.size());
        assertEquals("Via Roma 10, 20121, Milano, Italia", suggestions.get(0).label);
        LatLng location = suggestions.get(0).location;
        assertEquals(45.46, location.getLatitude(), 0.000001);
        assertEquals(9.19, location.getLongitude(), 0.000001);
    }

    @Test
    public void parseSuggestionsSupportsCityOnlyResults() throws IOException {
        List<PhotonClient.Suggestion> suggestions = PhotonClient.parseSuggestions(
                "{\"features\":[{\"geometry\":{\"coordinates\":[9.19,45.46]},"
                        + "\"properties\":{\"name\":\"Milano\","
                        + "\"city\":\"Milano\",\"country\":\"Italia\"}}]}"
        );

        assertEquals(1, suggestions.size());
        assertEquals("Milano, Italia", suggestions.get(0).label);
    }

    @Test
    public void parseSuggestionsSkipsInvalidCoordinates() throws IOException {
        List<PhotonClient.Suggestion> suggestions = PhotonClient.parseSuggestions(
                "{\"features\":[{\"geometry\":{\"coordinates\":[300,95]},"
                        + "\"properties\":{\"name\":\"Invalid\"}}]}"
        );
        assertEquals(0, suggestions.size());
    }
}
