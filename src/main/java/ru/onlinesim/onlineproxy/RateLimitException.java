package ru.onlinesim.onlineproxy;

import com.google.gson.JsonElement;
import java.util.List;
import java.util.Map;

/** 429: rate limit or a per-proxy cooldown. */
public class RateLimitException extends ApiException {
    private static final long serialVersionUID = 1L;

    private final Integer retryAfter;

    /**
     * @param status     HTTP status
     * @param message    server {@code message}, else the HTTP reason
     * @param errors     field path → messages; {@code null} for none
     * @param body       the parsed response body, or {@code null}
     * @param retryAfter seconds from {@code Retry-After}, or {@code null}
     */
    public RateLimitException(
            int status, String message, Map<String, List<String>> errors, JsonElement body, Integer retryAfter) {
        super(status, message, errors, body);
        this.retryAfter = retryAfter;
    }

    /** @return seconds from the {@code Retry-After} header; {@code null} when the server sent none (e.g. the subscription limit) */
    public Integer getRetryAfter() {
        return retryAfter;
    }
}
