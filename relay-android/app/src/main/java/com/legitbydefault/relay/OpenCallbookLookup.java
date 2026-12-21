package com.legitbydefault.relay;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/** Explicit, on-demand lookup against OpenCallbook's public FCC ULS API. */
final class OpenCallbookLookup {
    private static final String API_BASE = "https://opencallbook.com/api/v1/licenses/";
    private static final int MAX_RESPONSE_BYTES = 256 * 1024;
    private static final Pattern VALID_CALLSIGN = Pattern.compile("[A-Z0-9]{3,10}");

    private OpenCallbookLookup() { }

    static final class Result {
        final String callsign;
        final String licenseeName;
        final String status;
        final String service;
        final String expirationDate;
        final String fccUrl;

        Result(String callsign, String licenseeName, String status, String service,
                String expirationDate, String fccUrl) {
            this.callsign = callsign;
            this.licenseeName = licenseeName;
            this.status = status;
            this.service = service;
            this.expirationDate = expirationDate;
            this.fccUrl = fccUrl;
        }
    }

    static Result lookup(String rawCallsign) throws IOException {
        String callsign = normalizeCallsign(rawCallsign);
        HttpURLConnection connection = null;
        try {
            URL url = new URL(API_BASE + URLEncoder.encode(callsign, "UTF-8"));
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "RELAY-Android/1.20");
            int status = connection.getResponseCode();
            if (status == HttpURLConnection.HTTP_NOT_FOUND) {
                throw new IOException("No FCC license record was found for " + callsign + ".");
            }
            if (status == 429) {
                throw new IOException("OpenCallbook rate limit reached. Try again later.");
            }
            if (status < 200 || status >= 300) {
                throw new IOException("OpenCallbook is temporarily unavailable (HTTP " + status + ").");
            }
            String body;
            try (InputStream input = connection.getInputStream()) {
                body = readLimited(input);
            }
            try {
                return parseResponse(callsign, body);
            } catch (JSONException | IllegalArgumentException e) {
                throw new IOException("OpenCallbook returned an unexpected license record.", e);
            }
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static String normalizeCallsign(String rawCallsign) {
        if (rawCallsign == null) throw new IllegalArgumentException("Enter a callsign.");
        String callsign = rawCallsign.trim().toUpperCase(Locale.US);
        if (!VALID_CALLSIGN.matcher(callsign).matches()) {
            throw new IllegalArgumentException("Use 3–10 letters or numbers without spaces or suffixes.");
        }
        return callsign;
    }

    static Result parseResponse(String requestedCallsign, String json) throws JSONException {
        JSONObject response = new JSONObject(json);
        String returnedCallsign = response.optString("callsign", "").trim().toUpperCase(Locale.US);
        if (!requestedCallsign.equals(returnedCallsign)) {
            throw new IllegalArgumentException("The returned callsign does not match the request.");
        }
        JSONObject licensee = response.optJSONObject("licensee");
        String name = licensee == null ? "" : licensee.optString("name", "");
        String fccUrl = response.optString("fcc_uls_url", "");
        if (!isSafeFccUrl(fccUrl)) {
            String licenseId = response.optString("license_id", "");
            if (licenseId.matches("[1-9][0-9]{0,11}")) {
                fccUrl = "https://wireless2.fcc.gov/UlsApp/UlsSearch/license.jsp?licKey=" + licenseId;
            } else {
                fccUrl = "https://wireless2.fcc.gov/UlsApp/UlsSearch/searchLicense.jsp";
            }
        }
        return new Result(returnedCallsign, name,
                response.optString("status", ""),
                response.optString("service", ""),
                response.optString("expired_date", ""), fccUrl);
    }

    private static boolean isSafeFccUrl(String value) {
        return value != null && value.matches(
                "https://wireless2\\.fcc\\.gov/UlsApp/UlsSearch/license\\.jsp\\?licKey=[0-9]{1,12}");
    }

    private static String readLimited(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        int total = 0;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > MAX_RESPONSE_BYTES) {
                throw new IOException("OpenCallbook response exceeded the size limit.");
            }
            output.write(buffer, 0, count);
        }
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }
}
