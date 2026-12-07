package ru.onlinesim.onlineproxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static ru.onlinesim.onlineproxy.Fake.fixture;
import static ru.onlinesim.onlineproxy.Fake.parse;
import static ru.onlinesim.onlineproxy.Fake.path;
import static ru.onlinesim.onlineproxy.Fake.query;

import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Client options, request encoding and response handling, through a fake transport. */
class ClientTest {
    @Test
    void versionMatchesBuildGradle() throws IOException {
        Matcher m = Pattern.compile("(?m)^version = '(.+)'$").matcher(Files.readString(Paths.get("build.gradle")));
        assertTrue(m.find());
        assertEquals(m.group(1), OnlineProxy.VERSION);
    }

    @Test
    void sendsTheTokenAsBearerHeaderAcceptAndUserAgentNoLangUnlessSet() {
        Fake f = Fake.client().json(fixture("get_api_client_v1_balance_200"));
        f.client.client().balance();
        Transport.Request call = f.last();
        assertEquals("GET", call.method());
        assertEquals("Bearer test-key", call.headers().get("Authorization"));
        assertEquals("application/json", call.headers().get("Accept"));
        assertEquals(
                "onlineproxy-java-api/" + OnlineProxy.VERSION, call.headers().get("User-Agent"));
        assertFalse(call.headers().containsKey("Content-Type"));
        assertNull(call.body());
        assertEquals(List.of(), query(call));
        assertEquals(Duration.ofSeconds(30), call.timeout());
    }

    @Test
    void appliesLangTimeoutAndABaseUrlWithoutTrailingSlash() {
        Fake f = Fake.client(b -> b.baseUrl("https://api.test/api").lang("ru").timeout(Duration.ofSeconds(5)))
                .json("{\"balance\":\"1.00\"}");
        f.client.client().balance();
        Transport.Request call = f.last();
        assertEquals(
                "https://api.test/api/client/v1/balance", call.uri().toString().split("\\?")[0]);
        assertEquals(List.of("lang=ru"), query(call));
        assertEquals(Duration.ofSeconds(5), call.timeout());
    }

    @Test
    void sendsNoAuthorizationWithoutAToken() {
        Fake f = Fake.client(b -> b.apiKey(null)).json("{\"balance\":\"1.00\"}");
        f.client.client().balance();
        assertFalse(f.last().headers().containsKey("Authorization"));
    }

    @Test
    void usesOnlineproxyIoByDefault() {
        Fake f = Fake.client(b -> b.baseUrl(OnlineProxy.DEFAULT_BASE_URL)).json("{\"balance\":\"1.00\"}");
        f.client.client().balance();
        assertEquals(
                "https://onlineproxy.io/api/client/v1/balance", f.last().uri().toString());
    }

    @Test
    void rejectsABadTimeout() {
        assertThrows(IllegalArgumentException.class, () -> OnlineProxy.builder().timeout(Duration.ZERO));
    }

    @Test
    void encodesListsWithBracketsBooleansAs10AndNestedFiltersOmitsEmptyValues() {
        Fake f = Fake.client().json("{\"data\":[]}").json(fixture("get_api_v1_sale_offer_200"));
        f.client
                .sale()
                .pools(
                        ProxyFilter.create()
                                .geoCountry("US", "DE")
                                .type()
                                .protocol("http")
                                .cityRotation(false),
                        null);
        assertEquals(
                List.of("geo_country[]=US", "geo_country[]=DE", "protocol[]=http", "city_rotation=0"),
                query(f.call(0)));
        f.client.sale().offer("shared", ProxyFilter.create().geoCountry("US").cityRotation(true), 7, "1.50", 3);
        assertEquals(
                List.of(
                        "filters[geo_country][]=US",
                        "filters[city_rotation]=1",
                        "filters[type]=shared",
                        "period=7",
                        "price=1.50",
                        "count=3"),
                query(f.call(1)));
    }

    @Test
    void rejectsANonPositivePathIdBeforeSending() {
        Fake f = Fake.client();
        assertThrows(IllegalArgumentException.class, () -> f.client.client().proxy(0));
        assertThrows(IllegalArgumentException.class, () -> f.client.orders().rotate(-1));
        assertEquals(List.of(), f.calls);
    }

    @Test
    void status401IsAuthExceptionWithTheServerMessage() {
        Fake f = Fake.client().reply(401, fixture("get_api_client_v1_balance_anon_401"));
        AuthException e =
                assertThrows(AuthException.class, () -> f.client.client().balance());
        assertInstanceOf(ApiException.class, e);
        assertInstanceOf(OnlineProxyException.class, e);
        assertEquals(401, e.getStatus());
        assertEquals("Unauthenticated.", e.getMessage());
        assertEquals(Map.of(), e.getErrors());
        assertEquals(parse("{\"message\":\"Unauthenticated.\"}"), e.getBody());
    }

    @Test
    void status403IsAuthException() {
        Fake f = Fake.client().reply(403, "{\"message\":\"This action is unauthorized.\"}");
        assertThrows(AuthException.class, () -> f.client.client().proxy(1));
    }

    @Test
    void status404IsNotFoundException() {
        Fake f = Fake.client().reply(404, fixture("get_api_v1_proxy-recoveries_proxy_recovery_404"));
        NotFoundException e =
                assertThrows(NotFoundException.class, () -> f.client.orders().recovery(9));
        assertEquals(404, e.getStatus());
        assertEquals("ProxyRecovery not found.", e.getMessage());
    }

    @Test
    void status422IsValidationExceptionWithErrors() {
        Fake f = Fake.client().reply(422, fixture("get_api_v1_sale_offer_422"));
        ValidationException e =
                assertThrows(ValidationException.class, () -> f.client.sale().offer("shared", null, 1, "1.00", 1));
        assertEquals(422, e.getStatus());
        assertEquals(
                List.of("The filters.type field is required."), e.getErrors().get("filters.type"));
        assertEquals(parse(fixture("get_api_v1_sale_offer_422")), e.getBody());
    }

    @Test
    void status429IsRateLimitExceptionWithRetryAfterNullWithoutTheHeader() {
        Fake f = Fake.client()
                .reply(429, fixture("post_api_client_v1_rotate_flow_429"), Map.of("Retry-After", "120"))
                .reply(429, "{\"message\":\"The limit of 25 active subscriptions has been reached\"}");
        RateLimitException first =
                assertThrows(RateLimitException.class, () -> f.client.client().rotate("t".repeat(64)));
        assertEquals(429, first.getStatus());
        assertEquals(120, first.getRetryAfter());
        assertEquals("Too many attempts. Try again in 120 seconds.", first.getMessage());
        RateLimitException second =
                assertThrows(RateLimitException.class, () -> f.client.sale().subscribe(null, "a@b.c"));
        assertNull(second.getRetryAfter());
    }

    @Test
    void status456IsBannedException() {
        Fake f = Fake.client().reply(456, "{\"message\":\"Banned\"}");
        BannedException e =
                assertThrows(BannedException.class, () -> f.client.client().balance());
        assertInstanceOf(ApiException.class, e);
        assertEquals(456, e.getStatus());
        assertEquals("Banned", e.getMessage());
    }

    @Test
    void status400And500AreApiExceptionABodyWithoutMessageGetsTheHttpReason() {
        Fake f = Fake.client()
                .reply(400, fixture("get_api_client_v1_rotate_anon_400"))
                .reply(500, "{}");
        ApiException first =
                assertThrows(ApiException.class, () -> f.client.client().rotate("t".repeat(64)));
        assertEquals(ApiException.class, first.getClass());
        assertEquals(400, first.getStatus());
        assertEquals("Proxy expired or doesn't exist.", first.getMessage());
        ApiException second =
                assertThrows(ApiException.class, () -> f.client.client().balance());
        assertEquals(500, second.getStatus());
        assertEquals("Internal Server Error", second.getMessage());
    }

    @Test
    void billingQuirkHttp200ErrorIsApiExceptionWithStatus200() {
        Fake f = Fake.client().json("{\"error\":\"Payment not found!\"}").json("{\"error\":\"WARNING_LOW_BALANCE\"}");
        ApiException e = assertThrows(ApiException.class, () -> f.client.sale().orderMany(null, 1, "1.00"));
        assertEquals(ApiException.class, e.getClass());
        assertEquals(200, e.getStatus());
        assertEquals("Payment not found!", e.getMessage());
        assertEquals(Map.of(), e.getErrors());
        assertEquals(parse("{\"error\":\"Payment not found!\"}"), e.getBody());
        ApiException low =
                assertThrows(ApiException.class, () -> f.client.account().checkBalance("1.00", 1));
        assertEquals("WARNING_LOW_BALANCE", low.getMessage());
    }

    @Test
    void aNonJsonBodyIsTransportExceptionWithStatusAndBodyExcerpt() {
        String html = "<html>" + "x".repeat(600) + "</html>";
        Fake f = Fake.client().reply(502, html).reply(200, "<html>ok</html>");
        TransportException e =
                assertThrows(TransportException.class, () -> f.client.client().balance());
        assertEquals(502, e.getStatus());
        assertEquals(html.substring(0, 500), e.getBody());
        assertEquals(
                200,
                assertThrows(TransportException.class, () -> f.client.client().balance())
                        .getStatus());
    }

    @Test
    void anEmptyBodyIsTransportException() {
        Fake f = Fake.client().reply(200, "");
        assertThrows(TransportException.class, () -> f.client.client().balance());
    }

    @Test
    void aNetworkFailureIsTransportExceptionWithoutStatus() {
        Fake f = Fake.client().fail(new ConnectException("refused"));
        TransportException e =
                assertThrows(TransportException.class, () -> f.client.client().balance());
        assertNull(e.getStatus());
        assertEquals("Network error: refused", e.getMessage());
        assertInstanceOf(ConnectException.class, e.getCause());
    }

    @Test
    void aTimeoutIsTransportException() {
        Fake f = Fake.client().fail(new HttpTimeoutException("timed out"));
        TransportException e =
                assertThrows(TransportException.class, () -> f.client.client().balance());
        assertNull(e.getStatus());
        assertEquals("Request timed out after 30000 ms", e.getMessage());
    }

    @Test
    void status204IsNotParsed() {
        Fake f = Fake.client().reply(204, null);
        f.client.client().setFingerprint(5, null);
        assertEquals("client/v1/proxies/5/fingerprint", path(f.last()));
    }
}
