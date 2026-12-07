package ru.onlinesim.onlineproxy.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import ru.onlinesim.onlineproxy.ApiException;
import ru.onlinesim.onlineproxy.AuthException;
import ru.onlinesim.onlineproxy.BalanceCheck;
import ru.onlinesim.onlineproxy.BannedException;
import ru.onlinesim.onlineproxy.BatchOrder;
import ru.onlinesim.onlineproxy.BuyerOrder;
import ru.onlinesim.onlineproxy.CatalogItem;
import ru.onlinesim.onlineproxy.DeferredOrder;
import ru.onlinesim.onlineproxy.Feedback;
import ru.onlinesim.onlineproxy.FingerprintProfiles;
import ru.onlinesim.onlineproxy.NotFoundException;
import ru.onlinesim.onlineproxy.OnlineProxy;
import ru.onlinesim.onlineproxy.Order;
import ru.onlinesim.onlineproxy.OrderUpdate;
import ru.onlinesim.onlineproxy.Page;
import ru.onlinesim.onlineproxy.ProtocolChange;
import ru.onlinesim.onlineproxy.Proxy;
import ru.onlinesim.onlineproxy.ProxyFilter;
import ru.onlinesim.onlineproxy.ProxyRecovery;
import ru.onlinesim.onlineproxy.RateLimitException;
import ru.onlinesim.onlineproxy.Subscription;
import ru.onlinesim.onlineproxy.Transport;
import ru.onlinesim.onlineproxy.TransportException;
import ru.onlinesim.onlineproxy.ValidationException;
import ru.onlinesim.onlineproxy.VpnConfig;

/** MockOnlineProxy through the real client: every operation, every control helper, errors and cooldowns. */
class MockOnlineProxyTest {
    private static final ProxyFilter DE = ProxyFilter.create().geoCountry("DE");
    private static final ProxyFilter US = ProxyFilter.create().geoCountry("US");

    /** A mock with one DE private proxy bought for a day. */
    private static final class WithProxy {
        final MockOnlineProxy mock;
        final OnlineProxy client;
        final Proxy proxy;

        WithProxy() {
            this(MockOptions.defaults());
        }

        WithProxy(MockOptions options) {
            mock = new MockOnlineProxy(options);
            client = mock.client();
            proxy = client.client().order(DE, 1, "2.50");
        }

        Proxy shared() {
            return client.client().order(US, 1, "0.90");
        }
    }

    private static JsonElement json(Object model) {
        return JsonParser.parseString(model.toString());
    }

    private static JsonElement json(String text) {
        return JsonParser.parseString(text);
    }

    /** Sends a raw request through the mock's transport. */
    private static Transport.Response raw(MockOnlineProxy mock, String method, String path, String body)
            throws Exception {
        return mock.transport()
                .send(new Transport.Request(
                        method,
                        URI.create("https://x.test/api/" + path),
                        Map.of("Authorization", "Bearer mock-key"),
                        body,
                        Duration.ofSeconds(1)));
    }

    private static <T extends Throwable> T status(Class<T> type, int status, Executable call) {
        T e = assertThrows(type, call);
        if (e instanceof ApiException) assertEquals(status, ((ApiException) e).getStatus());
        return e;
    }

    @Nested
    class AuthAndTransport {
        @Test
        void aMissingOrWrongTokenIs401Unauthenticated() {
            MockOnlineProxy mock = new MockOnlineProxy();
            for (String key : new String[] {"nope", ""}) {
                AuthException e = assertThrows(
                        AuthException.class,
                        () -> mock.client(b -> b.apiKey(key)).client().balance());
                assertEquals(401, e.getStatus());
                assertEquals("Unauthenticated.", e.getMessage());
            }
        }

        @Test
        void rotateCatalogAndCountriesNeedNoToken() {
            MockOnlineProxy mock = new MockOnlineProxy();
            OnlineProxy anon = mock.client(b -> b.apiKey(null));
            assertEquals(2, anon.sale().catalog().size());
            assertEquals(List.of("DE", "US"), anon.sale().countries());
            status(ApiException.class, 400, () -> anon.client().rotate("t".repeat(64)));
            assertThrows(AuthException.class, () -> anon.sale().pools());
        }

        @Test
        void worksAsTheTransportOfAClientBuiltByHandWithAnyBaseUrlLogsRequests() {
            MockOnlineProxy mock =
                    new MockOnlineProxy(MockOptions.defaults().apiKey("k").balance("5.00"));
            OnlineProxy client = OnlineProxy.builder()
                    .apiKey("k")
                    .lang("de")
                    .transport(mock.transport())
                    .build();
            assertEquals("5.00", client.client().balance().balance());
            client.client().tariffs(DE);
            List<MockRequest> requests = mock.requests();
            assertEquals(2, requests.size());
            MockRequest first = requests.get(0);
            assertEquals("GET", first.method());
            assertEquals("client/v1/balance", first.path());
            assertEquals(Map.of("lang", List.of("de")), first.query());
            assertNull(first.body());
            assertEquals("Bearer k", first.headers().get("authorization"));
            assertEquals("application/json", first.headers().get("accept"));
            assertEquals("client/v1/tariffs", requests.get(1).path());
            assertEquals(List.of("DE"), requests.get(1).query().get("geo_country[]"));
            assertEquals("de", requests.get(1).query("lang"));
        }

        @Test
        void anUnknownRouteIsANonJson404AWrongMethod405() throws Exception {
            MockOnlineProxy mock = new MockOnlineProxy();
            assertEquals(404, raw(mock, "GET", "nope", null).status());
            assertEquals(405, raw(mock, "POST", "client/v1/balance", "{}").status());
            assertThrows(NotFoundException.class, () -> mock.client().orders().recovery(1));
        }
    }

    @Nested
    class ClientApi {
        @Test
        void filtersValuesOfOffersInStockGeoCountryAsAnObjectAboveTwoCountries() throws Exception {
            MockOnlineProxy mock = new MockOnlineProxy();
            OnlineProxy client = mock.client();
            assertEquals(
                    json("{\"geo_country\":[\"DE\",\"US\"],\"geo_region\":[\"Land Berlin\",\"New York\"],"
                            + "\"geo_city\":[{\"geo_city\":\"Berlin\",\"geo_country\":\"DE\"},{\"geo_city\":\"New York\",\"geo_country\":\"US\"}],"
                            + "\"geo_operator\":[{\"geo_operator\":\"Vodafone\",\"geo_country\":\"DE\"},"
                            + "{\"geo_operator\":\"Verizon\",\"geo_country\":\"US\"}],"
                            + "\"type\":[\"private\",\"shared\"],\"protocol\":[\"http\",\"socks5\"]}"),
                    json(client.client().filters()));
            mock.addOffer(new MockOffer("GB", "shared", "EE", "London", List.of("http"), Map.of(1, "1.00"), 1));
            JsonElement rawBody =
                    json(raw(mock, "GET", "client/v1/filters", null).text());
            assertEquals(
                    json("{\"0\":\"DE\",\"2\":\"US\",\"4\":\"GB\"}"),
                    rawBody.getAsJsonObject().get("geo_country"));
            assertEquals(List.of("DE", "US", "GB"), client.client().filters().geoCountry());
            assertEquals(
                    List.of("US"),
                    client.client()
                            .filters(ProxyFilter.create().type("shared").protocol("socks5"))
                            .geoCountry());
            mock.setStock("US", "shared", 0);
            assertEquals(
                    List.of("GB"),
                    client.client().filters(ProxyFilter.create().type("shared")).geoCountry());
        }

        @Test
        void tariffsMinimumPricePerPeriodAmongMatchingOffers() {
            OnlineProxy client = new MockOnlineProxy().client();
            assertEquals(
                    json(
                            "[{\"period\":1,\"price\":\"0.90\"},{\"period\":7,\"price\":\"5.00\"},{\"period\":30,\"price\":\"18.00\"}]"),
                    json(client.client().tariffs()));
            assertEquals(
                    json(
                            "[{\"period\":1,\"price\":\"2.50\"},{\"period\":7,\"price\":\"12.00\"},{\"period\":30,\"price\":\"40.00\"}]"),
                    json(client.client().tariffs(DE)));
            assertEquals(List.of(), client.client().tariffs(ProxyFilter.create().geoCountry("FR")));
        }

        @Test
        void order201ProxyStockMinusOneBalanceMinusPriceDeterministicToken() {
            WithProxy w = new WithProxy();
            assertEquals(
                    json(
                            "{\"id\":1,\"login\":\"user1\",\"password\":\"pass1\",\"protocol\":\"http\","
                                    + "\"host\":\"proxy1.mock.invalid\",\"port\":10001,\"geo_country\":\"DE\",\"geo_city\":\"Berlin\","
                                    + "\"geo_operator\":\"Vodafone\",\"private\":true,"
                                    + "\"rotate_ip_url\":\"https://onlineproxy.io/api/client/v1/rotate?token=t"
                                    + "0".repeat(62) + "1\","
                                    + "\"rotate_ip_freq\":0,\"rotate_ip_freq_options\":null,\"city_rotation\":true,\"rotate_city_freq\":0,"
                                    + "\"start_at\":\"2026-01-01T00:00:00.000000Z\",\"stop_at\":\"2026-01-02T00:00:00.000000Z\"}"),
                    json(w.proxy));
            assertEquals("97.50", w.mock.balance());
            assertEquals("97.50", w.client.client().balance().balance());
            assertEquals(1, w.mock.orders().size());
            Proxy socks = w.client.client().order(US.protocol("socks5"), 7, "5.00");
            assertEquals("socks5", socks.protocol());
            assertFalse(socks.isPrivate());
            assertFalse(socks.cityRotation());
        }

        @Test
        void order422ForMissingOrInvalidPeriodAndPrice400ForAWrongPriceNoStockOrLowBalance() throws Exception {
            MockOnlineProxy mock = new MockOnlineProxy(MockOptions.defaults().balance("1.00"));
            OnlineProxy client = mock.client();
            ValidationException invalid = assertThrows(
                    ValidationException.class, () -> client.client().order(0, "1"));
            assertEquals(
                    List.of("The selected period is invalid."),
                    invalid.getErrors().get("period"));
            JsonElement missing =
                    json(raw(mock, "POST", "client/v1/order", "{}").text());
            assertEquals(
                    "The period field is required. (and 1 more error)",
                    missing.getAsJsonObject().get("message").getAsString());
            assertEquals(
                    "No proxies available to order",
                    status(ApiException.class, 400, () -> client.client().order(DE, 1, "2.40"))
                            .getMessage());
            assertEquals(
                    "Low Balance",
                    status(ApiException.class, 400, () -> client.client().order(DE, 1, "2.50"))
                            .getMessage());
            mock.setBalance("100.00");
            mock.setStock("DE", "private", 0);
            status(ApiException.class, 400, () -> client.client().order(DE, 1, "2.50"));
        }

        @Test
        void proxiesProxyExpireAdvanceClockActiveVsFinished() {
            WithProxy w = new WithProxy();
            OnlineProxy client = w.client;
            assertEquals(List.of(w.proxy.id()), ids(client.client().proxies()));
            assertEquals(List.of(), client.client().proxies(true));
            w.mock.advanceClock(86_400);
            assertEquals(List.of(), client.client().proxies());
            assertEquals(List.of(w.proxy.id()), ids(client.client().proxies(true)));
            assertEquals(w.proxy.id(), client.client().proxy(w.proxy.id()).id());
            assertEquals(
                    "Order not found.",
                    assertThrows(NotFoundException.class, () -> client.client().proxy(99))
                            .getMessage());

            Proxy second = client.client().order(DE, 1, "2.50");
            w.mock.expire(second.id());
            assertEquals(List.of(), client.client().proxies());
            assertThrows(IllegalStateException.class, () -> w.mock.expire(99));
        }

        @Test
        void updateProxyValuesChange422AboveSixtyOrUnsupportedCityRotation400WhenExpired() {
            WithProxy w = new WithProxy();
            Proxy updated = w.client.client().updateProxy(w.proxy.id(), 5, 2);
            assertEquals(5, updated.rotateIpFreq());
            assertEquals(2, updated.rotateCityFreq());
            assertEquals(
                    List.of("The rotate ip freq must not be greater than 60."),
                    assertThrows(
                                    ValidationException.class,
                                    () -> w.client.client().updateProxy(w.proxy.id(), 61, null))
                            .getErrors()
                            .get("rotate_ip_freq"));
            Proxy shared = w.shared();
            assertThrows(ValidationException.class, () -> w.client.client().updateProxy(shared.id(), null, 8));
            w.mock.expire(w.proxy.id());
            assertEquals(
                    "Proxy expired.",
                    status(ApiException.class, 400, () -> w.client.client().updateProxy(w.proxy.id(), 0, null))
                            .getMessage());
        }

        @Test
        void rotateCity202AgainWithin180sIs429ThenAllowedAfterAdvanceClock() {
            WithProxy w = new WithProxy();
            w.client.client().rotateCity(w.proxy.id());
            w.mock.advanceClock(30);
            RateLimitException e = assertThrows(
                    RateLimitException.class, () -> w.client.client().rotateCity(w.proxy.id()));
            assertEquals(150, e.getRetryAfter());
            assertEquals("Too many attempts. Try again in 150 seconds.", e.getMessage());
            w.mock.advanceClock(150);
            w.client.client().rotateCity(w.proxy.id());
            Proxy shared = w.shared();
            status(ApiException.class, 400, () -> w.client.client().rotateCity(shared.id()));
        }

        @Test
        void fingerprintProfilesSetResetUnknownValue422SharedProxy400() {
            WithProxy w = new WithProxy();
            long id = w.proxy.id();
            FingerprintProfiles p = w.client.client().fingerprintProfiles(id);
            assertNull(p.current());
            assertTrue(p.profiles().contains("Linux"));
            w.client.client().setFingerprint(id, "Linux");
            assertEquals("Linux", w.client.client().fingerprintProfiles(id).current());
            assertEquals(
                    List.of("Invalid fingerprint value."),
                    assertThrows(
                                    ValidationException.class,
                                    () -> w.client.client().setFingerprint(id, "BeOS"))
                            .getErrors()
                            .get("fingerprint"));
            w.client.client().setFingerprint(id, null);
            assertNull(w.client.client().fingerprintProfiles(id).current());
            Proxy shared = w.shared();
            assertEquals(
                    "Provider doesn't support fingerprint.",
                    status(ApiException.class, 400, () -> w.client.client().fingerprintProfiles(shared.id()))
                            .getMessage());
            status(ApiException.class, 400, () -> w.client.client().setFingerprint(shared.id(), null));
            status(ValidationException.class, 422, () -> w.client.client().setFingerprint(shared.id(), "Linux"));
        }

        @Test
        void rotateByToken202Then429Within120s400UnknownOrExpired422Missing() {
            WithProxy w = new WithProxy();
            String url = w.proxy.rotateIpUrl();
            w.client.client().rotate(url);
            List<MockRequest> requests = w.mock.requests();
            assertNull(requests.get(requests.size() - 1).headers().get("authorization"));
            w.mock.advanceClock(119);
            RateLimitException e = assertThrows(
                    RateLimitException.class, () -> w.client.client().rotate(url));
            assertEquals(1, e.getRetryAfter());
            assertEquals("Too many attempts. Try again in 1 seconds.", e.getMessage());
            w.mock.advanceClock(1);
            w.client.client().rotate(url);
            assertEquals(
                    "Proxy expired or doesn't exist.",
                    status(ApiException.class, 400, () -> w.client.client().rotate("u".repeat(64)))
                            .getMessage());
            assertEquals(
                    List.of("The token field is required."),
                    status(
                                    ValidationException.class,
                                    422,
                                    () -> w.client.client().rotate(""))
                            .getErrors()
                            .get("token"));
            w.mock.expire(w.proxy.id());
            w.mock.advanceClock(200);
            status(ApiException.class, 400, () -> w.client.client().rotate(url));
        }
    }

    @Nested
    class Sale {
        @Test
        void catalogSharedThenPrivatePeriods1730NullWhenOutOfStock() {
            List<CatalogItem> catalog = new MockOnlineProxy().client().sale().catalog();
            String none = "{\"type\":\"shared\",\"price\":null}";
            assertEquals(
                    json("{\"country\":\"DE\",\"types\":[" + none + ",{\"type\":\"private\",\"price\":\"2.50\"}],"
                            + "\"periods\":["
                            + "{\"period\":1,\"types\":[" + none + ",{\"type\":\"private\",\"price\":\"2.50\"}]},"
                            + "{\"period\":7,\"types\":[" + none + ",{\"type\":\"private\",\"price\":\"12.00\"}]},"
                            + "{\"period\":30,\"types\":[" + none + ",{\"type\":\"private\",\"price\":\"40.00\"}]}]}"),
                    json(catalog.get(0)));
            assertEquals(
                    json("[{\"type\":\"shared\",\"price\":\"0.90\"},{\"type\":\"private\",\"price\":null}]"),
                    json(catalog.get(1).types().toString()));
        }

        @Test
        void poolsOneItemPerPeriodCountryTypeAndPriceWithTheStock() {
            OnlineProxy client = new MockOnlineProxy().client();
            assertEquals(
                    json(
                            "[{\"filters\":{\"geo_country\":\"DE\",\"type\":\"private\"},\"count\":5,\"price\":\"12.00\",\"period\":7}]"),
                    json(client.sale().pools(DE, 7).toString()));
            assertEquals(6, client.sale().pools().size());
            assertEquals(
                    3,
                    client.sale()
                            .pools(ProxyFilter.create().cityRotation(true), null)
                            .size());
        }

        @Test
        void offerCharacteristics400WhenTheStockIsShort422ForABadCount() {
            OnlineProxy client = new MockOnlineProxy().client();
            assertEquals(
                    json(
                            "{\"geo_city\":[\"Berlin\"],\"geo_operator\":[\"Vodafone\"],\"rotate\":{\"configurable\":true,\"freq\":null},"
                                    + "\"network\":[\"4g\"],\"vpn\":false,\"fingerprint_supported\":true}"),
                    json(client.sale().offer("private", null, 1, "2.50", 5)));
            status(ApiException.class, 400, () -> client.sale().offer("private", null, 1, "2.50", 6));
            assertNotNull(
                    status(ValidationException.class, 422, () -> client.sale().offer("private", null, 1, "2.50", 11))
                            .getErrors()
                            .get("count"));
        }

        @Test
        void orderManyOrderAtThePoolPrice400ForAnotherPriceOrLowFunds422ForAShowcaseProxy() {
            MockOnlineProxy mock = new MockOnlineProxy(MockOptions.defaults().balance("3.00"));
            OnlineProxy client = mock.client();
            Order order = client.sale().orderMany(DE, 1, "2.50");
            assertEquals(1, order.id());
            assertEquals("2.50", order.price());
            assertEquals("0.75", order.fee());
            assertEquals("1.75", order.income());
            assertEquals("IPv4", order.ipVersion());
            assertEquals("Land Berlin", order.geoRegion());
            assertNull(order.batchOrderId());
            assertEquals("0.50", mock.balance());
            assertEquals(
                    "No proxies available to order",
                    status(ApiException.class, 400, () -> client.sale().orderMany(null, 1, "2.49"))
                            .getMessage());
            assertEquals(
                    "Insufficient funds.",
                    status(ApiException.class, 400, () -> client.sale().orderMany(null, 1, "2.50"))
                            .getMessage());
            assertEquals(
                    List.of("The proxy_id is invalid."),
                    status(ValidationException.class, 422, () -> client.sale().orderMany(null, 1, "2.50", 1L, "x"))
                            .getErrors()
                            .get("proxy_id"));
        }

        @Test
        void batchOrderAllOrNothingCreatedOrdersCarryBatchOrderId() {
            MockOnlineProxy mock = new MockOnlineProxy();
            OnlineProxy client = mock.client();
            BatchOrder batch = client.sale().batchOrder(US, 1, "0.90", 3);
            assertEquals(1, batch.id());
            assertEquals(3, batch.count());
            assertEquals("new", batch.status());
            assertEquals("0.90", batch.price());
            assertEquals(List.of("US"), batch.filters().geoCountry());
            assertEquals(List.of(), batch.filters().type());
            assertFalse(batch.filters().cityRotation());
            assertEquals(
                    List.of(1L, 1L, 1L),
                    mock.orders().stream().map(MockOrder::batchOrderId).collect(Collectors.toList()));
            assertEquals("97.30", mock.balance());
            status(ApiException.class, 400, () -> client.sale().batchOrder(null, 1, "0.90", 3));
            assertEquals(3, mock.orders().size());
            Page<BuyerOrder> page = client.orders().list();
            assertEquals(
                    List.of(1L, 1L, 1L),
                    page.data().stream().map(Order::batchOrderId).collect(Collectors.toList()));
        }

        @Test
        void subscribe201AnIdenticalOne200While400InStock429At25() {
            MockOnlineProxy mock = new MockOnlineProxy();
            OnlineProxy client = mock.client();
            assertEquals(
                    "Proxy in stock",
                    status(ApiException.class, 400, () -> client.sale().subscribe(DE, "me@example.com"))
                            .getMessage());
            mock.setStock("DE", "private", 0);
            Subscription sub = client.sale().subscribe(DE, 7, "me@example.com");
            assertEquals("me@example.com", sub.email());
            assertEquals(7, sub.period());
            assertNull(sub.satisfiedAt());
            assertEquals(List.of("DE"), sub.filters().geoCountry());
            assertEquals(json(sub), json(client.sale().subscribe(DE, 7, "me@example.com")));
            for (int i = 1; i < 25; i++) client.sale().subscribe(DE, "u" + i + "@example.com");
            RateLimitException e =
                    assertThrows(RateLimitException.class, () -> client.sale().subscribe(DE, "last@example.com"));
            assertNull(e.getRetryAfter());
            assertThrows(ValidationException.class, () -> client.sale().subscribe(null, "not-an-email"));
        }

        @Test
        void deferredOrdersCreateNoDebitListFilterByStatusAndRecent() {
            MockOnlineProxy mock = new MockOnlineProxy(MockOptions.defaults().balance("0.00"));
            OnlineProxy client = mock.client();
            DeferredOrder deferred = client.sale().createDeferredOrder(DE, 1, "2.50");
            assertEquals("new", deferred.status());
            assertEquals("2.50", deferred.price());
            assertNull(deferred.orderId());
            assertEquals(List.of("DE"), deferred.filters().geoCountry());
            assertEquals("0.00", mock.balance());
            assertEquals(
                    json("[" + deferred + "]"),
                    json(client.sale().deferredOrders().toString()));
            assertEquals(List.of(), client.sale().deferredOrders("success", null));
            mock.advanceClock(31 * 60);
            assertEquals(List.of(), client.sale().deferredOrders(null, true));
            status(ApiException.class, 400, () -> client.sale().createDeferredOrder(null, 1, "9.99"));
        }
    }

    @Nested
    class Orders {
        @Test
        void listNewestFirst15PerPageLinksAndMetaFromToFilter() {
            MockOnlineProxy mock = new MockOnlineProxy(MockOptions.defaults()
                    .balance("1000.00")
                    .offers(List.of(
                            new MockOffer("DE", "private", "O2", "Munich", List.of("http"), Map.of(1, "1.00"), 20))));
            OnlineProxy client = mock.client();
            for (int i = 0; i < 16; i++) {
                client.client().order(1, "1.00");
                mock.advanceClock(60);
            }
            Page<BuyerOrder> first = client.orders().list();
            assertEquals(15, first.data().size());
            assertEquals(16, first.data().get(0).id());
            assertEquals(1, first.meta().currentPage());
            assertEquals(2, first.meta().lastPage());
            assertEquals(1, first.meta().from());
            assertEquals(15, first.meta().to());
            assertEquals(16, first.meta().total());
            assertEquals(15, first.meta().perPage());
            assertEquals(
                    "https://onlineproxy.io/api/v1/orders/buyer?page=2",
                    first.links().next());
            assertEquals(List.of(1L), ids(client.orders().list(null, null, 2).data()));
            Page<BuyerOrder> empty = client.orders().list(null, null, 3);
            assertNull(empty.meta().from());
            assertNull(empty.meta().to());
            Page<BuyerOrder> window = client.orders().list("2026-01-01T00:01:00Z", "2026-01-01T00:02:00Z", null);
            assertEquals(List.of(3L, 2L), ids(window.data()));
            // Without an offset the backend reads UTC+3.
            assertEquals(
                    List.of(3L, 2L),
                    ids(client.orders()
                            .list("2026-01-01 03:01:00", "2026-01-01T03:02:00+0300", null)
                            .data()));
            assertThrows(ValidationException.class, () -> client.orders().list("nope", null, null));
        }

        @Test
        void updateRotationAndProlongPeriod422ForAnUnavailablePeriod400WhenExpired() {
            WithProxy w = new WithProxy();
            long id = w.proxy.id();
            Order order = w.client
                    .orders()
                    .update(id, OrderUpdate.create().rotateIpFreq(10).prolongPeriod(7));
            assertEquals(10, order.rotateIpFreq());
            assertEquals(7, order.prolongPeriod());
            assertNull(w.client
                    .orders()
                    .update(id, OrderUpdate.create().prolongPeriod(null))
                    .prolongPeriod());
            assertEquals(
                    List.of("The selected renewal period is not available."),
                    assertThrows(
                                    ValidationException.class,
                                    () -> w.client
                                            .orders()
                                            .update(id, OrderUpdate.create().prolongPeriod(14)))
                            .getErrors()
                            .get("prolong_period"));
            w.mock.expire(id);
            assertEquals(
                    "Proxy expired.",
                    status(ApiException.class, 400, () -> w.client.orders().update(id, OrderUpdate.create()))
                            .getMessage());
        }

        @Test
        void rotate202Then429Within60sIpRotatedAtSet() {
            WithProxy w = new WithProxy();
            long id = w.proxy.id();
            assertEquals(60, w.client.orders().rotate(id).rotateIpAvailableIn());
            w.mock.advanceClock(59);
            assertEquals(
                    1,
                    assertThrows(
                                    RateLimitException.class,
                                    () -> w.client.orders().rotate(id))
                            .getRetryAfter());
            w.mock.advanceClock(1);
            assertEquals(60, w.client.orders().rotate(id).rotateIpAvailableIn());
            assertEquals(
                    "2026-01-01T00:01:00.000000Z",
                    w.client.orders().list().data().get(0).ipRotatedAt());
        }

        @Test
        void credentialsExternalIpAndVpnConfig400OnceExpired() {
            WithProxy w = new WithProxy();
            long id = w.proxy.id();
            assertEquals(
                    json("{\"protocol\":\"http\",\"host\":\"proxy1.mock.invalid\",\"port\":10001,\"login\":\"user1\","
                            + "\"password\":\"pass1\"}"),
                    json(w.client.orders().credentials(id)));
            assertEquals("192.0.2.1", w.client.orders().externalIp(id).ip());
            VpnConfig vpn = w.client.orders().vpnConfig(id);
            assertEquals("text/plain", vpn.contentType());
            assertEquals("config.ovpn", vpn.filename());
            assertTrue(new String(vpn.bytes(), StandardCharsets.UTF_8).contains("remote proxy1.mock.invalid"));
            w.mock.expire(id);
            List<Executable> calls = List.of(
                    () -> w.client.orders().credentials(id),
                    () -> w.client.orders().externalIp(id),
                    () -> w.client.orders().vpnConfig(id));
            for (Executable call : calls) {
                assertEquals(
                        "Order is not on sale",
                        status(ApiException.class, 400, call).getMessage());
            }
            assertThrows(NotFoundException.class, () -> w.client.orders().vpnConfig(99));
        }

        @Test
        void changeProtocol201WithChanges422ForTheSameProtocol400AfterTwoChanges() {
            WithProxy w = new WithProxy();
            long id = w.proxy.id();
            ProtocolChange change = w.client.orders().changeProtocol(id, "socks5");
            assertEquals(id, change.orderId());
            assertEquals("http", change.changes().get("protocol").from());
            assertEquals("socks5", change.changes().get("protocol").to());
            assertEquals("10001", change.changes().get("port").from());
            assertEquals("20001", change.changes().get("port").to());
            assertEquals("socks5", w.client.orders().credentials(id).protocol());
            assertEquals(20001, w.client.orders().credentials(id).port());
            assertThrows(ValidationException.class, () -> w.client.orders().changeProtocol(id, "socks5"));
            w.client.orders().changeProtocol(id, "http");
            assertEquals(
                    "Protocol change is not available.",
                    status(ApiException.class, 400, () -> w.client.orders().changeProtocol(id, "socks5"))
                            .getMessage());
        }

        @Test
        void recoverAndRecoverySuccessAtOnce400ForASharedProxy404UnknownRecovery() {
            WithProxy w = new WithProxy();
            ProxyRecovery recovery = w.client.orders().recover(w.proxy.id(), true);
            assertEquals(w.proxy.id(), recovery.orderId());
            assertTrue(recovery.replaceAllowed());
            assertEquals("success", recovery.status());
            assertEquals(0, recovery.availableIn());
            assertEquals(json(recovery), json(w.client.orders().recovery(recovery.id())));
            assertEquals(
                    "ProxyRecovery not found.",
                    assertThrows(
                                    NotFoundException.class,
                                    () -> w.client.orders().recovery(999))
                            .getMessage());
            Proxy shared = w.shared();
            assertEquals(
                    "Recovery is not supported.",
                    status(ApiException.class, 400, () -> w.client.orders().recover(shared.id(), false))
                            .getMessage());
        }

        @Test
        void feedback201FirstThenAnUpdateKeepsOmittedFields422ForAShortReview() throws Exception {
            WithProxy w = new WithProxy();
            long id = w.proxy.id();
            Feedback created = w.client.orders().feedback(id, true, null);
            assertEquals(id, created.orderId());
            assertEquals(true, created.rating());
            assertNull(created.review());
            Feedback updated = w.client.orders().feedback(id, null, "Works fine");
            assertEquals(created.id(), updated.id());
            assertEquals(true, updated.rating());
            assertEquals("Works fine", updated.review());
            assertEquals(
                    200,
                    raw(w.mock, "POST", "v1/orders/" + id + "/feedback", "{\"rating\":false}")
                            .status());
            status(ValidationException.class, 422, () -> w.client.orders().feedback(id, null, "no"));
        }
    }

    @Nested
    class Account {
        @Test
        void paymentNumbersCheckBalancePeriodsFee() {
            WithProxy w = new WithProxy();
            OnlineProxy client = w.client;
            assertEquals(
                    0,
                    new BigDecimal("97.5")
                            .compareTo(client.account().payment().payment().balance()));
            assertEquals(
                    0,
                    new BigDecimal("2.5")
                            .compareTo(client.account().payment().payment().spent()));
            assertNull(client.account().payment().bonus());
            BalanceCheck lack = client.account().checkBalance("40.00", 3);
            assertEquals(
                    json("{\"enough\":false,\"lack\":\"22.50\",\"bonus_usage\":\"0.00\",\"bonus_left\":\"0.00\","
                            + "\"bonus_credit\":\"0.00\",\"balance_usage\":\"97.50\",\"balance_left\":\"0.00\"}"),
                    json(lack));
            BalanceCheck enough = client.account().checkBalance("1.00", 2);
            assertTrue(enough.enough());
            assertEquals("2.00", enough.balanceUsage());
            assertEquals("95.50", enough.balanceLeft());
            assertThrows(ValidationException.class, () -> client.account().checkBalance("1.00", 11));
            assertEquals(List.of(1, 7, 14, 30), client.account().periods());
            assertEquals(
                    json("{\"percent\":30,\"min\":\"0.30\"}"),
                    json(client.account().fee()));
        }
    }

    @Nested
    class Control {
        @Test
        void failNextStatusWithDefaultBodiesAPathFilter429RetryAfter456BillingQuirk() {
            MockOnlineProxy mock = new MockOnlineProxy();
            OnlineProxy client = mock.client();
            mock.failNext(401);
            assertEquals(
                    "Unauthenticated.",
                    assertThrows(AuthException.class, () -> client.client().balance())
                            .getMessage());
            mock.failNext(404);
            assertThrows(NotFoundException.class, () -> client.client().balance());
            mock.failNext(422, "{\"message\":\"Bad.\",\"errors\":{\"period\":[\"Bad.\"]}}");
            assertEquals(
                    List.of("Bad."),
                    assertThrows(
                                    ValidationException.class,
                                    () -> client.client().balance())
                            .getErrors()
                            .get("period"));
            mock.failNext(429);
            RateLimitException limited =
                    assertThrows(RateLimitException.class, () -> client.client().balance());
            assertEquals(60, limited.getRetryAfter());
            assertEquals("Too Many Attempts.", limited.getMessage());
            mock.failNext(456);
            assertThrows(BannedException.class, () -> client.client().balance());
            mock.failNext(400, "{\"message\":\"Nope\"}");
            assertEquals(
                    "Nope",
                    status(ApiException.class, 400, () -> client.client().balance())
                            .getMessage());
            assertThrows(IllegalArgumentException.class, () -> mock.failNext(400, "not json"));

            mock.failNext(200, "{\"error\":\"WARNING_LOW_BALANCE\"}", "v1/sale/order");
            assertEquals("100.00", client.client().balance().balance());
            ApiException billing =
                    status(ApiException.class, 200, () -> client.sale().orderMany(null, 1, "2.50"));
            assertEquals(ApiException.class, billing.getClass());
            assertEquals("WARNING_LOW_BALANCE", billing.getMessage());
            assertEquals(List.of(), mock.orders());
        }

        @Test
        void failNextTransportANonJsonBodyOnce() {
            MockOnlineProxy mock = new MockOnlineProxy();
            OnlineProxy client = mock.client();
            mock.failNextTransport();
            assertEquals(
                    502,
                    assertThrows(TransportException.class, () -> client.client().balance())
                            .getStatus());
            mock.failNextTransport(503, "v1/config/fee");
            assertNotNull(client.client().balance());
            TransportException e = assertThrows(
                    TransportException.class, () -> client.account().fee());
            assertInstanceOf(TransportException.class, e);
            assertEquals(503, e.getStatus());
            assertNotNull(client.account().fee());
        }

        @Test
        void setBalanceAddOfferSetStockThrowsForAnUnknownOfferOptionsValidated() {
            MockOnlineProxy mock = new MockOnlineProxy();
            mock.setBalance("0.50");
            assertEquals("0.50", mock.balance());
            assertThrows(IllegalArgumentException.class, () -> mock.setBalance("1.234"));
            assertThrows(IllegalStateException.class, () -> mock.setStock("FR", "private", 1));
            assertThrows(IllegalArgumentException.class, () -> mock.advanceClock(-1));
            assertThrows(
                    IllegalArgumentException.class, () -> MockOptions.defaults().balance("x"));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new MockOffer("FR", "shared", "Orange", "Paris", List.of("http"), Map.of(14, "0,40"), 1));
            mock.addOffer(new MockOffer("FR", "shared", "Orange", "Paris", List.of("http"), Map.of(14, "0.40"), 1));
            assertEquals(
                    json("[{\"period\":14,\"price\":\"0.40\"}]"),
                    json(mock.client()
                            .client()
                            .tariffs(ProxyFilter.create().geoCountry("FR"))
                            .toString()));
        }

        @Test
        void clockOptionSetsTheStartResetRestoresBalanceOffersClockAndClearsOrdersAndLogs() {
            MockOnlineProxy mock =
                    new MockOnlineProxy(MockOptions.defaults().clock(Instant.parse("2030-05-01T12:00:00Z")));
            OnlineProxy client = mock.client();
            Proxy proxy = client.client().order(DE, 7, "12.00");
            assertEquals("2030-05-01T12:00:00.000000Z", proxy.startAt());
            assertEquals("2030-05-08T12:00:00.000000Z", proxy.stopAt());
            mock.advanceClock(100);
            mock.setStock("DE", "private", 0);
            mock.failNext(500);
            mock.reset();
            assertEquals(List.of(), mock.orders());
            assertEquals(List.of(), mock.requests());
            assertEquals("100.00", mock.balance());
            assertEquals("100.00", client.client().balance().balance());
            Proxy again = client.client().order(DE, 7, "12.00");
            assertEquals(1, again.id());
            assertEquals("2030-05-01T12:00:00.000000Z", again.startAt());
        }

        @Test
        void ordersReturnsSnapshots() {
            WithProxy w = new WithProxy();
            MockOrder before = w.mock.orders().get(0);
            assertEquals(w.proxy.id(), before.id());
            assertEquals("2.50", before.price());
            assertEquals(Instant.parse("2026-01-02T00:00:00Z"), before.stopAt());
            w.mock.expire(before.id());
            assertEquals(Instant.parse("2026-01-02T00:00:00Z"), before.stopAt());
            assertEquals(
                    Instant.parse("2026-01-01T00:00:00Z"),
                    w.mock.orders().get(0).stopAt());
        }
    }

    private static List<Long> ids(List<? extends Object> items) {
        return items.stream()
                .map(o -> o instanceof Proxy ? ((Proxy) o).id() : ((Order) o).id())
                .collect(Collectors.toList());
    }
}
