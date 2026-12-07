package ru.onlinesim.onlineproxy.mock;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One request the mock received. Immutable. */
public final class MockRequest {
    private final String method;
    private final String path;
    private final Map<String, List<String>> query;
    private final String body;
    private final Map<String, String> headers;

    MockRequest(String method, String path, Map<String, List<String>> query, String body, Map<String, String> headers) {
        this.method = method;
        this.path = path;
        Map<String, List<String>> q = new LinkedHashMap<>();
        query.forEach((k, v) -> q.put(k, List.copyOf(v)));
        this.query = Collections.unmodifiableMap(q);
        this.body = body;
        this.headers = Collections.unmodifiableMap(new LinkedHashMap<>(headers));
    }

    /** @return {@code GET}, {@code POST} or {@code PUT} */
    public String method() {
        return method;
    }

    /** @return path relative to {@code /api/}, e.g. {@code client/v1/balance}, {@code v1/sale/pools} */
    public String path() {
        return path;
    }

    /** @return decoded query parameters in the order sent; a repeated key ({@code geo_country[]}) has every value */
    public Map<String, List<String>> query() {
        return query;
    }

    /**
     * @param key query key, e.g. {@code token} or {@code filters[type]}
     * @return its first value, or {@code null}
     */
    public String query(String key) {
        List<String> values = query.get(key);
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    /** @return the JSON body as sent, {@code null} without one */
    public String body() {
        return body;
    }

    /** @return request headers, lowercase names (unmodifiable) */
    public Map<String, String> headers() {
        return headers;
    }

    @Override
    public String toString() {
        return method + " " + path + " " + query + (body == null ? "" : " " + body);
    }
}
