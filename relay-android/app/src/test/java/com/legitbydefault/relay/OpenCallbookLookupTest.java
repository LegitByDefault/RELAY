package com.legitbydefault.relay;

import org.json.JSONException;
import org.junit.Test;

import static org.junit.Assert.*;

public class OpenCallbookLookupTest {
    @Test
    public void parsesLicenseAndBuildsSafeFccLink() throws Exception {
        String json = "{"
                + "\"callsign\":\"W1AW\","
                + "\"status\":\"Active\","
                + "\"service\":\"Amateur\","
                + "\"expired_date\":\"2034-01-01\","
                + "\"license_id\":\"123456789\","
                + "\"licensee\":{\"name\":\"ARRL HQ OPERATORS CLUB\",\"address\":\"private\}" 
                + "}";
        OpenCallbookLookup.Result result = OpenCallbookLookup.parseResponse("W1AW", json);
        assertEquals("W1AW", result.callsign);
        assertEquals("ARRL HQ OPERATORS CLUB", result.licenseeName);
        assertEquals("Active", result.status);
        assertEquals("Amateur", result.service);
        assertEquals("2034-01-01", result.expirationDate);
        assertEquals("https://wireless2.fcc.gov/UlsApp/UlsSearch/license.jsp?licKey=123456789", result.fccUrl);
    }

    @Test
    public void rejectsMismatchedResponseCallsign() throws Exception {
        try {
            OpenCallbookLookup.parseResponse("W1AW", "{\"callsign\":\"K1ABC\"}");
            fail("Expected mismatch rejection");
        } catch (IllegalArgumentException expected) { }
    }

    @Test
    public void ignoresUntrustedFccUrlAndUsesOfficialSearch() throws Exception {
        OpenCallbookLookup.Result result = OpenCallbookLookup.parseResponse("W1AW",
                "{\"callsign\":\"W1AW\",\"fcc_uls_url\":\"https://example.com/steal\"}");
        assertEquals("https://wireless2.fcc.gov/UlsApp/UlsSearch/searchLicense.jsp", result.fccUrl);
    }

    @Test
    public void normalizesCallsAndRejectsSuffixesOrInjection() {
        assertEquals("W1AW", OpenCallbookLookup.normalizeCallsign(" w1aw "));
        assertEquals("SYKE452", OpenCallbookLookup.normalizeCallsign("syke452"));
        assertInvalid("W1AW/P");
        assertInvalid("W1AW?x=1");
        assertInvalid("AB");
        assertInvalid(null);
    }

    @Test
    public void rejectsInvalidJson() throws Exception {
        try {
            OpenCallbookLookup.parseResponse("W1AW", "not-json");
            fail("Expected JSON failure");
        } catch (JSONException expected) { }
    }

    private static void assertInvalid(String value) {
        try {
            OpenCallbookLookup.normalizeCallsign(value);
            fail("Expected invalid callsign rejection: " + value);
        } catch (IllegalArgumentException expected) { }
    }
}
