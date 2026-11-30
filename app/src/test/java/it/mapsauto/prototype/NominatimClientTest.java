package it.mapsauto.prototype;

import org.junit.Test;
import org.maplibre.android.geometry.LatLng;

import java.io.IOException;

import static org.junit.Assert.assertEquals;

public class NominatimClientTest {
    @Test
    public void buildSearchUrlEncodesAddressAndLimitsResults() throws IOException {
        assertEquals(
                "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1"
                        + "&q=Piazza+Duomo%2C+Milano",
                NominatimClient.buildSearchUrl(" Piazza Duomo, Milano ")
        );
    }

    @Test
    public void parsePlaceReadsLatitudeAndLongitude() throws IOException {
        LatLng point = NominatimClient.parsePlace("[{\"lat\":\"45.4642\","
                + "\"lon\":\"9.1900\",\"display_name\":\"Milano\"}]");

        assertEquals(45.4642, point.getLatitude(), 0.000001);
        assertEquals(9.1900, point.getLongitude(), 0.000001);
    }

    @Test
    public void buildReverseUrlUsesGpsCoordinates() throws IOException {
        assertEquals(
                "https://nominatim.openstreetmap.org/reverse?format=jsonv2"
                        + "&lat=45.4642&lon=9.19",
                NominatimClient.buildReverseUrl(new LatLng(45.4642, 9.19))
        );
    }

    @Test
    public void parseAddressReturnsReverseGeocodedDisplayName() throws IOException {
        assertEquals("Via Roma, Milano, Italia",
                NominatimClient.parseAddress("{\"display_name\":"
                        + "\"Via Roma, Milano, Italia\"}"));
    }

    @Test(expected = IOException.class)
    public void parseAddressRejectsMissingAddress() throws IOException {
        NominatimClient.parseAddress("{\"error\":\"Unable to geocode\"}");
    }

    @Test(expected = IOException.class)
    public void parsePlaceReportsNoSearchResults() throws IOException {
        NominatimClient.parsePlace("[]");
    }

    @Test(expected = IOException.class)
    public void buildSearchUrlRejectsEmptyAddress() throws IOException {
        NominatimClient.buildSearchUrl("  ");
    }
}
