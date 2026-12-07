package ru.onlinesim.onlineproxy;

import com.google.gson.JsonElement;
import java.util.List;
import java.util.Map;

/** 401 or 403: missing or wrong token, API access disabled, IP not allowed, or someone else's resource. */
public class AuthException extends ApiException {
    private static final long serialVersionUID = 1L;

    /**
     * @param status  HTTP status
     * @param message server {@code message}, else the HTTP reason
     * @param errors  field path → messages; {@code null} for none
     * @param body    the parsed response body, or {@code null}
     */
    public AuthException(int status, String message, Map<String, List<String>> errors, JsonElement body) {
        super(status, message, errors, body);
    }
}
