package ru.onlinesim.onlineproxy;

import com.google.gson.JsonElement;
import java.util.List;
import java.util.Map;

/** 422: validation failed; see {@link #getErrors()}. */
public class ValidationException extends ApiException {
    private static final long serialVersionUID = 1L;

    /**
     * @param status  HTTP status
     * @param message server {@code message}, else the HTTP reason
     * @param errors  field path → messages; {@code null} for none
     * @param body    the parsed response body, or {@code null}
     */
    public ValidationException(int status, String message, Map<String, List<String>> errors, JsonElement body) {
        super(status, message, errors, body);
    }
}
