package com.legitbydefault.relay;

import org.json.JSONException;
import org.json.JSONObject;

/** Extracts the transcript field from Vosk's JSON result payloads. */
final class VoskResultParser {
    private VoskResultParser() { }

    static String extractText(String resultJson) {
        if (resultJson == null || resultJson.trim().isEmpty()) return "";
        try {
            String text = new JSONObject(resultJson).optString("text", "");
            return text == null ? "" : text.trim();
        } catch (JSONException malformed) {
            throw new IllegalArgumentException("Vosk returned malformed result JSON", malformed);
        }
    }
}
