package ru.onlinesim.onlineproxy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * OnlineProxy API client. Immutable and thread-safe.
 *
 * <pre>{@code
 * OnlineProxy client = new OnlineProxy(System.getenv("ONLINEPROXY_KEY"));
 * String balance = client.client().balance().balance(); // "97.50"
 * }</pre>
 */
public final class OnlineProxy {
    /** Default API root; the client appends {@code client/v1/…} or {@code v1/…}. */
    public static final String DEFAULT_BASE_URL = "https://onlineproxy.io/api/";
    /** Default per-request timeout. */
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);
    /** Package version, sent in {@code User-Agent: onlineproxy-java-api/<VERSION>}. */
    public static final String VERSION = "1.0.0";

    private static final int BODY_EXCERPT = 500;
    private static final Pattern FILENAME =
            Pattern.compile("filename\\*?=(?:UTF-8'')?\"?([^\";]+)\"?", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private final String apiKey;
    private final String baseUrl;
    private final String lang;
    private final Duration timeout;
    private final Transport transport;

    private final ClientApi client;
    private final SaleApi sale;
    private final OrdersApi orders;
    private final AccountApi account;

    /**
     * Client with default options.
     *
     * @param apiKey API token ({@code <id>|<secret>}); {@code null} for the calls that need none ({@code rotate},
     *               {@code sale().catalog}, {@code sale().countries})
     */
    public OnlineProxy(String apiKey) {
        this(builder().apiKey(apiKey));
    }

    private OnlineProxy(Builder b) {
        this.apiKey = b.apiKey == null || b.apiKey.isEmpty() ? null : b.apiKey;
        this.baseUrl = b.baseUrl.endsWith("/") ? b.baseUrl : b.baseUrl + "/";
        this.lang = b.lang == null || b.lang.isEmpty() ? null : b.lang;
        this.timeout = b.timeout;
        this.transport = b.transport != null ? b.transport : new HttpTransport();

        Requester request = new Requester() {
            @Override
            public JsonElement json(String method, String path, Map<String, ?> query, JsonElement body, boolean auth) {
                return OnlineProxy.this.json(method, path, query, body, auth);
            }

            @Override
            public VpnConfig download(String path) {
                return OnlineProxy.this.download(path);
            }
        };
        this.client = new ClientApi(request);
        this.sale = new SaleApi(request);
        this.orders = new OrdersApi(request);
        this.account = new AccountApi(request);
    }

    /** @return a builder for a client with custom options */
    public static Builder builder() {
        return new Builder();
    }

    /** @return Client API ({@code client/v1}): balance, tariffs, buying one proxy, managing proxies, rotation */
    public ClientApi client() {
        return client;
    }

    /** @return catalog and purchases ({@code v1/sale}, {@code v1/deferred-orders}) */
    public SaleApi sale() {
        return sale;
    }

    /** @return bought orders ({@code v1/orders}, {@code v1/proxy-recoveries}) */
    public OrdersApi orders() {
        return orders;
    }

    /** @return balances and configuration ({@code v1/user}, {@code v1/config}) */
    public AccountApi account() {
        return account;
    }

    /** The one request function every section calls. */
    private JsonElement json(String method, String path, Map<String, ?> query, JsonElement body, boolean auth) {
        Transport.Response response = send(method, path, query, body, auth);
        int status = response.status();
        if (status == 204) return null;
        JsonElement data = parseJson(response);
        if (status < 200 || status >= 300) throw toApiException(response, data);
        // Billing quirk: HTTP 200 {"error": "Payment not found!"} instead of an error status.
        if (data.isJsonObject()) {
            JsonObject obj = data.getAsJsonObject();
            String error = Json.string(obj.get("error"));
            if (error != null
                    && obj.get("error").getAsJsonPrimitive().isString()
                    && obj.keySet().stream().allMatch(k -> k.equals("error") || k.equals("message"))) {
                throw new ApiException(status, error, null, data);
            }
        }
        return data;
    }

    private VpnConfig download(String path) {
        Transport.Response response = send("GET", path, Map.of(), null, true);
        int status = response.status();
        if (status < 200 || status >= 300) throw toApiException(response, parseJson(response));
        String disposition = response.header("Content-Disposition");
        Matcher m = FILENAME.matcher(disposition == null ? "" : disposition);
        String contentType = response.header("Content-Type");
        if (contentType == null) contentType = "application/octet-stream";
        return new VpnConfig(contentType.split(";")[0].trim(), m.find() ? m.group(1) : null, response.body());
    }

    private Transport.Response send(String method, String path, Map<String, ?> query, JsonElement body, boolean auth) {
        Map<String, Object> params = new LinkedHashMap<>(query);
        params.put("lang", lang);
        String qs = encodeQuery(params);
        URI uri = URI.create(baseUrl + path + (qs.isEmpty() ? "" : "?" + qs));

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/json");
        headers.put("User-Agent", "onlineproxy-java-api/" + VERSION);
        if (auth && apiKey != null) headers.put("Authorization", "Bearer " + apiKey);
        if (body != null) headers.put("Content-Type", "application/json");

        try {
            // JsonElement.toString() keeps explicit nulls ({"fingerprint":null}).
            return transport.send(
                    new Transport.Request(method, uri, headers, body == null ? null : body.toString(), timeout));
        } catch (HttpTimeoutException | SocketTimeoutException e) {
            throw new TransportException("Request timed out after " + timeout.toMillis() + " ms", null, "", e);
        } catch (IOException e) {
            throw new TransportException("Network error: " + e.getMessage(), null, "", e);
        }
    }

    private static JsonElement parseJson(Transport.Response response) {
        String text = response.text();
        JsonElement data;
        try {
            data = Json.parse(text);
        } catch (JsonParseException e) {
            data = null;
        }
        if (data == null) {
            String excerpt = text.length() > BODY_EXCERPT ? text.substring(0, BODY_EXCERPT) : text;
            throw new TransportException(
                    "HTTP " + response.status() + ": response is not JSON", response.status(), excerpt, null);
        }
        return data;
    }

    /** Non-2xx JSON answer → the exception class of its status. */
    private static ApiException toApiException(Transport.Response response, JsonElement data) {
        int status = response.status();
        JsonObject body = data.isJsonObject() ? data.getAsJsonObject() : new JsonObject();
        String message = Json.string(body.get("message"));
        if (message == null || message.isEmpty()) message = reason(status);
        Map<String, List<String>> errors = new LinkedHashMap<>();
        JsonElement raw = body.get("errors");
        if (raw != null && raw.isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : raw.getAsJsonObject().entrySet()) {
                List<String> messages = new ArrayList<>();
                JsonArray list = e.getValue().isJsonArray() ? e.getValue().getAsJsonArray() : new JsonArray();
                if (!e.getValue().isJsonArray()) list.add(e.getValue());
                list.forEach(m -> messages.add(Json.string(m)));
                errors.put(e.getKey(), List.copyOf(messages));
            }
        }
        if (status == 401 || status == 403) return new AuthException(status, message, errors, data);
        if (status == 456) return new BannedException(status, message, errors, data);
        if (status == 404) return new NotFoundException(status, message, errors, data);
        if (status == 422) return new ValidationException(status, message, errors, data);
        if (status == 429) {
            String header = response.header("Retry-After");
            Integer seconds = null;
            if (header != null && DIGITS.matcher(header.trim()).matches()) {
                try {
                    seconds = Integer.valueOf(header.trim());
                } catch (NumberFormatException ignored) {
                    // larger than an int: treat as absent
                }
            }
            return new RateLimitException(status, message, errors, data, seconds);
        }
        return new ApiException(status, message, errors, data);
    }

    private static String reason(int status) {
        switch (status) {
            case 400:
                return "Bad Request";
            case 401:
                return "Unauthorized";
            case 403:
                return "Forbidden";
            case 404:
                return "Not Found";
            case 422:
                return "Unprocessable Entity";
            case 429:
                return "Too Many Requests";
            case 456:
                return "Banned";
            case 500:
                return "Internal Server Error";
            case 502:
                return "Bad Gateway";
            case 503:
                return "Service Unavailable";
            default:
                return "HTTP " + status;
        }
    }

    /** Booleans {@code 1}/{@code 0}, collections {@code key[]}, maps {@code key[sub]}; null/empty values are omitted. */
    static String encodeQuery(Map<String, ?> params) {
        List<String> out = new ArrayList<>();
        params.forEach((key, value) -> encode(key, value, out));
        return String.join("&", out);
    }

    private static void encode(String key, Object value, List<String> out) {
        if (value == null) return;
        if (value instanceof Collection) {
            for (Object item : (Collection<?>) value) encode(key + "[]", item, out);
        } else if (value instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet())
                encode(key + "[" + e.getKey() + "]", e.getValue(), out);
        } else {
            String s = value instanceof Boolean ? ((Boolean) value ? "1" : "0") : value.toString();
            if (s.isEmpty()) return;
            out.add(URLEncoder.encode(key, StandardCharsets.UTF_8) + "="
                    + URLEncoder.encode(s, StandardCharsets.UTF_8));
        }
    }

    /** Options of {@link OnlineProxy}. */
    public static final class Builder {
        private String apiKey;
        private String baseUrl = DEFAULT_BASE_URL;
        private String lang;
        private Duration timeout = DEFAULT_TIMEOUT;
        private Transport transport;

        private Builder() {}

        /**
         * @param apiKey API token, sent as {@code Authorization: Bearer <apiKey>}, never in the URL
         * @return this builder
         */
        public Builder apiKey(String apiKey) {
            this.apiKey = apiKey;
            return this;
        }

        /**
         * @param baseUrl API root, default {@code https://onlineproxy.io/api/}; trailing slash optional
         * @return this builder
         */
        public Builder baseUrl(String baseUrl) {
            URI.create(Objects.requireNonNull(baseUrl, "baseUrl"));
            this.baseUrl = baseUrl;
            return this;
        }

        /**
         * @param lang language of server messages ({@code lang} query parameter), e.g. {@code en}, {@code ru}; sent
         *             only when set
         * @return this builder
         */
        public Builder lang(String lang) {
            this.lang = lang;
            return this;
        }

        /**
         * @param timeout per-request timeout, default 30 s
         * @return this builder
         */
        public Builder timeout(Duration timeout) {
            if (timeout == null || timeout.isNegative() || timeout.isZero())
                throw new IllegalArgumentException("timeout must be positive");
            this.timeout = timeout;
            return this;
        }

        /**
         * @param transport HTTP transport, default {@link HttpTransport}
         * @return this builder
         */
        public Builder transport(Transport transport) {
            this.transport = transport;
            return this;
        }

        /** @return the client */
        public OnlineProxy build() {
            return new OnlineProxy(this);
        }
    }
}
