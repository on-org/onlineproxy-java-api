package ru.onlinesim.onlineproxy;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Sends one HTTP request. The default is {@link HttpTransport} ({@code java.net.http}); pass your own to
 * {@link OnlineProxy.Builder#transport(Transport)} for a proxy, a custom TLS setup, or a fake in tests
 * ({@link ru.onlinesim.onlineproxy.mock.MockOnlineProxy#transport()}).
 *
 * <p>Throw {@link java.net.http.HttpTimeoutException} (or {@link java.net.SocketTimeoutException}) when
 * {@link Request#timeout()} runs out and any other {@link IOException} for network failures: the client maps
 * both to {@link TransportException}.
 */
@FunctionalInterface
public interface Transport {
    /**
     * Sends the request and returns the response, whatever its HTTP status.
     *
     * @param request the request to send
     * @return the response
     * @throws IOException on network failure or timeout
     */
    Response send(Request request) throws IOException;

    /** An HTTP request built by the client. */
    final class Request {
        private final String method;
        private final URI uri;
        private final Map<String, String> headers;
        private final String body;
        private final Duration timeout;

        /**
         * @param method  {@code GET}, {@code POST} or {@code PUT}
         * @param uri     full URI with the query string
         * @param headers request headers
         * @param body    JSON body, or {@code null} for none
         * @param timeout per-request timeout
         */
        public Request(String method, URI uri, Map<String, String> headers, String body, Duration timeout) {
            this.method = method;
            this.uri = uri;
            this.headers = Collections.unmodifiableMap(new LinkedHashMap<>(headers));
            this.body = body;
            this.timeout = timeout;
        }

        /** @return {@code GET}, {@code POST} or {@code PUT} */
        public String method() {
            return method;
        }

        /** @return full URI with the query string */
        public URI uri() {
            return uri;
        }

        /** @return request headers (unmodifiable) */
        public Map<String, String> headers() {
            return headers;
        }

        /** @return JSON body, or {@code null} for none */
        public String body() {
            return body;
        }

        /** @return per-request timeout */
        public Duration timeout() {
            return timeout;
        }
    }

    /** An HTTP response: status, headers and body bytes. */
    final class Response {
        private final int status;
        private final Map<String, String> headers;
        private final byte[] body;

        /**
         * @param status  HTTP status code
         * @param headers response headers (names are matched case-insensitively)
         * @param body    response body ({@code null} is treated as empty)
         */
        public Response(int status, Map<String, String> headers, byte[] body) {
            this.status = status;
            Map<String, String> lower = new LinkedHashMap<>();
            headers.forEach((k, v) -> lower.put(k.toLowerCase(Locale.ROOT), v));
            this.headers = Collections.unmodifiableMap(lower);
            this.body = body == null ? new byte[0] : body.clone();
        }

        /**
         * A response without headers.
         *
         * @param status HTTP status code
         * @param body   response body as UTF-8 text ({@code null} is treated as empty)
         */
        public Response(int status, String body) {
            this(status, Map.of(), body == null ? null : body.getBytes(StandardCharsets.UTF_8));
        }

        /** @return HTTP status code */
        public int status() {
            return status;
        }

        /** @return response headers with lowercase names (unmodifiable) */
        public Map<String, String> headers() {
            return headers;
        }

        /**
         * @param name header name, any case
         * @return the header value, or {@code null} when absent
         */
        public String header(String name) {
            return headers.get(name.toLowerCase(Locale.ROOT));
        }

        /** @return response body bytes (a copy), never {@code null} */
        public byte[] body() {
            return body.clone();
        }

        /** @return response body decoded as UTF-8 */
        public String text() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }
}
