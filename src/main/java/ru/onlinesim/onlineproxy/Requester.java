package ru.onlinesim.onlineproxy;

import com.google.gson.JsonElement;
import java.util.LinkedHashMap;
import java.util.Map;

/** Handle to the client's single request function, given to every section. */
interface Requester {
    /**
     * @param method {@code GET}, {@code POST} or {@code PUT}
     * @param path   relative to the base URL ({@code client/v1/balance}, {@code v1/sale/pools})
     * @param query  parameters; null/empty values are omitted, booleans become 1/0, collections {@code key[]},
     *               maps {@code key[sub]}
     * @param body   JSON body, or {@code null}
     * @param auth   send the bearer token
     * @return the parsed body; {@code null} for 204
     */
    JsonElement json(String method, String path, Map<String, ?> query, JsonElement body, boolean auth);

    /** GET of a file answer ({@code vpn-config}). */
    VpnConfig download(String path);

    default JsonElement get(String path, Map<String, ?> query) {
        return json("GET", path, query, null, true);
    }

    default JsonElement get(String path) {
        return json("GET", path, Map.of(), null, true);
    }

    default JsonElement send(String method, String path, JsonElement body) {
        return json(method, path, Map.of(), body, true);
    }

    /** {@code data} of an {@code api/v1} answer wrapped in {@code {data: …}}. */
    static JsonElement data(JsonElement res) {
        return res.getAsJsonObject().get("data");
    }

    /** Ordered map from key/value pairs; values may be {@code null}. */
    static Map<String, Object> query(Object... keyValues) {
        Map<String, Object> q = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) q.put((String) keyValues[i], keyValues[i + 1]);
        return q;
    }

    /** A path id: a positive integer, else {@link IllegalArgumentException} (never sent to the server). */
    static long id(long value) {
        if (value < 1) throw new IllegalArgumentException("Expected a positive id, got " + value);
        return value;
    }
}
