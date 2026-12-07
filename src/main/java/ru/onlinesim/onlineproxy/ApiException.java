package ru.onlinesim.onlineproxy;

import com.google.gson.JsonElement;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The API answered with an error: a non-2xx status with a JSON body, or a 2xx body that is only
 * {@code {"error": "..."}} (billing errors of {@code sale/order}, {@code sale/batchOrder}). Branch on the class or
 * {@link #getStatus()}, never on the message (it is localized).
 */
public class ApiException extends OnlineProxyException {
    private static final long serialVersionUID = 1L;

    private final int status;
    private final transient Map<String, List<String>> errors;
    private final transient JsonElement body;

    /**
     * @param status  HTTP status ({@code 200} for the billing quirk)
     * @param message server {@code message}, else the HTTP reason
     * @param errors  field path → messages; {@code null} for none
     * @param body    the parsed response body, or {@code null}
     */
    public ApiException(int status, String message, Map<String, List<String>> errors, JsonElement body) {
        super(message);
        this.status = status;
        this.errors = errors == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(errors));
        this.body = body;
    }

    /** @return HTTP status ({@code 200} for the billing quirk) */
    public int getStatus() {
        return status;
    }

    /** @return field path (dot notation, e.g. {@code filters.type}) → messages; empty unless the server sent {@code errors} */
    public Map<String, List<String>> getErrors() {
        return errors;
    }

    /** @return the parsed response body, or {@code null} */
    public JsonElement getBody() {
        return body;
    }
}
