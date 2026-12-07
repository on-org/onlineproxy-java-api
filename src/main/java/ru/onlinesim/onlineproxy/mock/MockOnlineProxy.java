package ru.onlinesim.onlineproxy.mock;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import ru.onlinesim.onlineproxy.OnlineProxy;
import ru.onlinesim.onlineproxy.Transport;

/**
 * In-process fake OnlineProxy API for tests: no network, no token, no money. Time stands still unless
 * {@link #advanceClock(long)} moves it. It is a {@link Transport} ({@link #transport()}) that answers like the real
 * backend; {@link #client()} returns a normal {@link OnlineProxy} wired to it. Control helpers change stock, balance
 * and time, queue failures and expose the state. Thread-safe: requests and helpers are serialised.
 *
 * <pre>{@code
 * MockOnlineProxy mock = new MockOnlineProxy(MockOptions.defaults().balance("10.00"));
 * OnlineProxy client = mock.client();
 * Proxy proxy = client.client().order(ProxyFilter.create().geoCountry("DE"), 1, "2.50");
 * client.client().rotate(proxy.rotateIpUrl());
 * }</pre>
 */
public final class MockOnlineProxy {
    /** Base URL of clients made by {@link #client()}. Never contacted: the mock answers in-process. */
    public static final String MOCK_BASE_URL = "https://mock.onlineproxy.invalid/api/";

    private final MockState state;
    private final Transport transport = this::handle;

    /** Mock with {@link MockOptions#defaults()}. */
    public MockOnlineProxy() {
        this(MockOptions.defaults());
    }

    /** @param options token, balance, offers, clock */
    public MockOnlineProxy(MockOptions options) {
        this.state = new MockState(Objects.requireNonNull(options, "options"));
    }

    /**
     * The fake transport; pass it to {@link OnlineProxy.Builder#transport(Transport)} when you build the client
     * yourself. Any base URL works.
     *
     * @return the transport
     */
    public Transport transport() {
        return transport;
    }

    /** @return a normal client wired to the mock, with the mock's token */
    public OnlineProxy client() {
        return client(b -> {});
    }

    /**
     * A normal client wired to the mock. The builder starts with the mock's token and {@link #MOCK_BASE_URL}; set
     * {@code apiKey} to test a wrong one, or any other client option. The transport is always the mock's.
     *
     * @param options changes to the client builder
     * @return the client
     */
    public OnlineProxy client(Consumer<OnlineProxy.Builder> options) {
        OnlineProxy.Builder b = OnlineProxy.builder().apiKey(state.apiKey).baseUrl(MOCK_BASE_URL);
        options.accept(b);
        return b.transport(transport).build();
    }

    /**
     * Sets the balance.
     *
     * @param amount USD decimal string, e.g. {@code "5.00"}
     * @throws IllegalArgumentException for anything but a decimal with at most 2 fraction digits
     */
    public synchronized void setBalance(String amount) {
        Long cents = MockState.toCents(amount);
        if (cents == null)
            throw new IllegalArgumentException("MockOnlineProxy: amount must be a decimal string, got " + amount);
        state.balance = cents;
    }

    /** @return the balance, USD decimal string, as {@code client().balance()} reports it */
    public synchronized String balance() {
        return MockState.fromCents(state.balance);
    }

    /**
     * Puts an offer on sale.
     *
     * @param offer the offer (the mock keeps a copy)
     */
    public synchronized void addOffer(MockOffer offer) {
        state.offers.add(Objects.requireNonNull(offer, "offer").copy());
    }

    /**
     * Sets the stock of the offer of {@code country} and {@code type}.
     *
     * @param country ISO 3166-1 alpha-2
     * @param type    {@code private} or {@code shared}
     * @param n       proxies on sale
     * @throws IllegalStateException when there is no such offer
     */
    public synchronized void setStock(String country, String type, int n) {
        MockOffer offer = state.offers.stream()
                .filter(o -> o.country().equals(country) && o.type().equals(type))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("MockOnlineProxy: no offer " + country + "/" + type));
        offer.stock = n;
    }

    /**
     * Moves the clock forward: cooldowns run down and orders expire.
     *
     * @param seconds seconds, {@code >= 0}
     */
    public synchronized void advanceClock(long seconds) {
        if (seconds < 0) throw new IllegalArgumentException("MockOnlineProxy: advanceClock needs seconds >= 0");
        state.now += seconds;
    }

    /**
     * The order ends now: it moves to {@code proxies(true)} and its operations answer 400.
     *
     * @param orderId order id
     * @throws IllegalStateException when there is no such order
     */
    public synchronized void expire(long orderId) {
        MockOrder order = state.orders.get(orderId);
        if (order == null) throw new IllegalStateException("MockOnlineProxy: no order " + orderId);
        order.stopAt = state.now;
    }

    /**
     * The next request answers {@code status} with the default body: {@code {"message": …}} per status,
     * {@code {message, errors: {}}} for 422; 429 adds {@code Retry-After: 60}.
     *
     * @param status HTTP status
     */
    public void failNext(int status) {
        failNext(status, null, null);
    }

    /**
     * The next request answers {@code status} with {@code body}. {@code failNext(200,
     * "{\"error\":\"WARNING_LOW_BALANCE\"}")} reproduces the billing quirk.
     *
     * @param status HTTP status
     * @param body   JSON body; {@code null} for the default of the status
     */
    public void failNext(int status, String body) {
        failNext(status, body, null);
    }

    /**
     * The next request to {@code path} answers {@code status} with {@code body}.
     *
     * @param status HTTP status
     * @param body   JSON body; {@code null} for the default of the status
     * @param path   path relative to {@code /api/}, e.g. {@code v1/sale/order}; {@code null} for any request
     * @throws IllegalArgumentException when {@code body} is not JSON
     */
    public synchronized void failNext(int status, String body, String path) {
        if (body != null) {
            try {
                JsonParser.parseString(body);
            } catch (JsonParseException e) {
                throw new IllegalArgumentException("MockOnlineProxy: body is not JSON: " + body, e);
            }
        }
        state.failures.add(new MockState.Failure(status, body, path, false));
    }

    /** The next request fails at transport level: a non-JSON body with HTTP 502. */
    public void failNextTransport() {
        failNextTransport(502, null);
    }

    /**
     * The next request (to {@code path} only, when given) fails at transport level: a non-JSON body with HTTP
     * {@code status}.
     *
     * @param status HTTP status
     * @param path   path relative to {@code /api/}; {@code null} for any request
     */
    public synchronized void failNextTransport(int status, String path) {
        state.failures.add(new MockState.Failure(status, null, path, true));
    }

    /** @return snapshots of the bought orders, oldest first */
    public synchronized List<MockOrder> orders() {
        List<MockOrder> out = new ArrayList<>();
        state.orders.values().forEach(o -> out.add(o.copy()));
        return List.copyOf(out);
    }

    /** @return every request received, in order (a copy) */
    public synchronized List<MockRequest> requests() {
        return List.copyOf(state.requests);
    }

    /** Back to the constructor's state: balance, offers, clock; no orders, logs or failures. */
    public synchronized void reset() {
        state.reset();
    }

    private synchronized Transport.Response handle(Transport.Request request) {
        URI uri = request.uri();
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        int at = path.indexOf("/api/");
        Map<String, String> headers = new LinkedHashMap<>();
        request.headers().forEach((k, v) -> headers.put(k.toLowerCase(Locale.ROOT), v));
        MockRequest req = new MockRequest(
                request.method().toUpperCase(Locale.ROOT),
                at < 0 ? path.replaceFirst("^/", "") : path.substring(at + 5),
                query(uri.getRawQuery()),
                request.body(),
                headers);
        state.requests.add(req);

        MockState.Failure failure = state.takeFailure(req.path());
        if (failure != null) {
            if (failure.transport) return html(failure.status, "Mock transport failure");
            JsonElement body =
                    failure.body != null ? JsonParser.parseString(failure.body) : Handlers.defaultBody(failure.status);
            Map<String, String> extra = failure.status == 429 ? Map.of("Retry-After", "60") : Map.of();
            return respond(new Handlers.Reply(failure.status, body, null, extra));
        }

        boolean known = false;
        for (Handlers.Route route : Handlers.ROUTES) {
            Matcher m = route.pattern.matcher(req.path());
            if (!m.matches()) continue;
            known = true;
            if (!route.methods.contains(req.method())) continue;
            if (!route.isPublic && !("Bearer " + state.apiKey).equals(headers.get("authorization"))) {
                return respond(Handlers.fail(401, "Unauthenticated."));
            }
            long[] params = new long[m.groupCount()];
            for (int i = 0; i < params.length; i++) params[i] = Long.parseLong(m.group(i + 1));
            return respond(route.handler.handle(state, req, params));
        }
        return known
                ? respond(Handlers.fail(405, "The method is not supported for this route."))
                : html(404, "Not Found");
    }

    private static Map<String, List<String>> query(String raw) {
        Map<String, List<String>> q = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return q;
        for (String pair : raw.split("&")) {
            String[] kv = pair.split("=", 2);
            q.computeIfAbsent(decode(kv[0]), k -> new ArrayList<>()).add(kv.length > 1 ? decode(kv[1]) : "");
        }
        return q;
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    private static Transport.Response respond(Handlers.Reply reply) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (reply.status == 204) return new Transport.Response(204, reply.headers, null);
        if (reply.text != null) {
            headers.putAll(reply.headers);
            return new Transport.Response(reply.status, headers, reply.text.getBytes(StandardCharsets.UTF_8));
        }
        headers.put("Content-Type", "application/json");
        headers.putAll(reply.headers);
        // JsonElement.toString() keeps explicit nulls, like the backend's JSON.
        return new Transport.Response(
                reply.status, headers, reply.json.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static Transport.Response html(int status, String text) {
        return new Transport.Response(
                status,
                Map.of("Content-Type", "text/html"),
                ("<html><body>" + status + " " + text + "</body></html>").getBytes(StandardCharsets.UTF_8));
    }
}
