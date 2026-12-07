package ru.onlinesim.onlineproxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static ru.onlinesim.onlineproxy.Fake.body;
import static ru.onlinesim.onlineproxy.Fake.fixture;
import static ru.onlinesim.onlineproxy.Fake.parse;
import static ru.onlinesim.onlineproxy.Fake.path;
import static ru.onlinesim.onlineproxy.Fake.query;

import java.util.List;
import org.junit.jupiter.api.Test;

/** {@code client.client()} (Client API) through a fake transport with the captures as answers. */
class ClientApiTest {
    private static final String PROXY = fixture("get_api_client_v1_proxies_order_flow_200");

    @Test
    void balanceGetsClientV1BalanceMoneyStaysAString() {
        Fake f = Fake.client().json(fixture("get_api_client_v1_balance_200"));
        assertEquals("97.50", f.client.client().balance().balance());
        assertEquals("GET", f.last().method());
        assertEquals("client/v1/balance", path(f.last()));
    }

    @Test
    void filtersListsSentAsObjectsWithNumericKeysBecomeListsInOrder() {
        Fake f = Fake.client().json(fixture("get_api_client_v1_filters_200"));
        AvailableFilters filters = f.client
                .client()
                .filters(ProxyFilter.create().geoCountry("US", "DE").type("private"));
        assertEquals("client/v1/filters", path(f.last()));
        assertEquals(List.of("geo_country[]=US", "geo_country[]=DE", "type[]=private"), query(f.last()));
        assertEquals(
                parse(
                        "{\"geo_country\":[\"US\",\"DE\",\"GB\"],\"geo_region\":[\"New York\",\"Land Berlin\",\"England\"],"
                                + "\"geo_city\":[{\"geo_city\":\"New York\",\"geo_country\":\"US\"},{\"geo_city\":\"Berlin\",\"geo_country\":\"DE\"},"
                                + "{\"geo_city\":\"London\",\"geo_country\":\"GB\"}],"
                                + "\"geo_operator\":[{\"geo_operator\":\"Verizon\",\"geo_country\":\"US\"},{\"geo_operator\":\"Telekom\",\"geo_country\":\"DE\"},"
                                + "{\"geo_operator\":\"EE\",\"geo_country\":\"GB\"}],"
                                + "\"type\":[\"private\",\"shared\"],\"protocol\":[\"http\",\"socks5\"]}"),
                parse(filters.toString()));
        assertEquals("Berlin", filters.geoCity().get(1).geoCity());
        assertEquals("DE", filters.geoOperator().get(1).geoCountry());
    }

    @Test
    void filtersPlainArraysAndNullItemsStayAsTheyAre() {
        String json = "{\"geo_country\":[\"RU\",null],\"geo_region\":[],\"geo_city\":[],\"geo_operator\":[],"
                + "\"type\":[\"shared\"],\"protocol\":[\"http\"]}";
        Fake f = Fake.client().json(json);
        AvailableFilters filters = f.client.client().filters();
        assertEquals(parse(json), parse(filters.toString()));
        assertNull(filters.geoCountry().get(1));
        assertEquals(List.of(), query(f.last()));
    }

    @Test
    void filtersAndTariffsDropCityRotation() {
        Fake f = Fake.client().json(fixture("get_api_client_v1_filters_200")).json("[]");
        f.client.client().filters(ProxyFilter.create().cityRotation(true));
        f.client.client().tariffs(ProxyFilter.create().cityRotation(true));
        assertEquals(List.of(), query(f.call(0)));
        assertEquals(List.of(), query(f.call(1)));
    }

    @Test
    void tariffsGetsClientV1TariffsWithFilters() {
        Fake f = Fake.client().json(fixture("get_api_client_v1_tariffs_200"));
        List<Tariff> tariffs =
                f.client.client().tariffs(ProxyFilter.create().geoCountry("UA").protocol("http", "socks5"));
        assertEquals(7, tariffs.get(1).period());
        assertEquals("3.25", tariffs.get(1).price());
        assertEquals(List.of("geo_country[]=UA", "protocol[]=http", "protocol[]=socks5"), query(f.last()));
    }

    @Test
    void orderPostsClientV1OrderWithAJsonBodyEmptyFiltersOmitted() {
        Fake f = Fake.client().reply(201, PROXY).reply(201, PROXY);
        Proxy proxy = f.client
                .client()
                .order(
                        ProxyFilter.create()
                                .geoCountry("DE")
                                .geoCity()
                                .type("private")
                                .cityRotation(false),
                        1,
                        "2.50");
        assertEquals(parse(PROXY), parse(proxy.toString()));
        assertTrue(proxy.isPrivate());
        assertNull(proxy.rotateIpFreqOptions());
        Transport.Request call = f.call(0);
        assertEquals("POST", call.method());
        assertEquals("client/v1/order", path(call));
        assertEquals("application/json", call.headers().get("Content-Type"));
        assertEquals(
                parse("{\"filters\":{\"geo_country\":[\"DE\"],\"type\":[\"private\"],\"city_rotation\":false},"
                        + "\"period\":1,\"price\":\"2.50\"}"),
                body(call));
        f.client.client().order(7, "12.00");
        assertEquals(parse("{\"period\":7,\"price\":\"12.00\"}"), body(f.call(1)));
    }

    @Test
    void proxiesGetsClientV1ProxiesExpiredAs10OmittedWhenUnset() {
        Fake f = Fake.client()
                .json(fixture("get_api_client_v1_proxies_flow_200"))
                .json(fixture("get_api_client_v1_proxies_200"))
                .json("[]");
        List<Proxy> list = f.client.client().proxies();
        assertEquals(3122, list.get(0).id());
        assertTrue(list.get(0).isPrivate());
        assertEquals(List.of(), f.client.client().proxies(true));
        f.client.client().proxies(false);
        assertEquals(List.of(), query(f.call(0)));
        assertEquals(List.of("expired=1"), query(f.call(1)));
        assertEquals(List.of("expired=0"), query(f.call(2)));
    }

    @Test
    void proxyGetsClientV1ProxiesId404IsNotFound() {
        Fake f = Fake.client().json(PROXY).reply(404, fixture("get_api_client_v1_proxies_order_404"));
        assertEquals(parse(PROXY), parse(f.client.client().proxy(3122).toString()));
        assertEquals("client/v1/proxies/3122", path(f.call(0)));
        assertEquals(
                "Order not found.",
                assertThrows(NotFoundException.class, () -> f.client.client().proxy(1))
                        .getMessage());
    }

    @Test
    void updateProxyPutsClientV1ProxiesId422CarriesErrors() {
        Fake f = Fake.client()
                .json(fixture("put_api_client_v1_proxies_order_flow_200"))
                .reply(422, fixture("put_api_client_v1_proxies_order_flow_422"));
        assertEquals(3122, f.client.client().updateProxy(3122, 0, 2).id());
        assertEquals("PUT", f.call(0).method());
        assertEquals(parse("{\"rotate_ip_freq\":0,\"rotate_city_freq\":2}"), body(f.call(0)));
        ValidationException e =
                assertThrows(ValidationException.class, () -> f.client.client().updateProxy(3122, 61, null));
        assertEquals(
                List.of("The rotate ip freq must not be greater than 60."),
                e.getErrors().get("rotate_ip_freq"));
        assertEquals(parse("{\"rotate_ip_freq\":61}"), body(f.call(1)));
    }

    @Test
    void rotateCityPostsWithoutBody() {
        Fake f = Fake.client().reply(202, "{\"message\":\"Proxy server within the city will be changed soon.\"}");
        f.client.client().rotateCity(3122);
        assertEquals("POST", f.last().method());
        assertEquals("client/v1/proxies/3122/rotate-city", path(f.last()));
        assertNull(f.last().body());
    }

    @Test
    void fingerprintProfilesGetsASharedProxyIs400() {
        Fake f = Fake.client()
                .json("{\"profiles\":[\"Windows 7\",\"Linux\"],\"current\":null}")
                .reply(400, fixture("get_api_client_v1_proxies_order_fingerprint-profiles_flow_400"));
        FingerprintProfiles p = f.client.client().fingerprintProfiles(5);
        assertEquals(List.of("Windows 7", "Linux"), p.profiles());
        assertNull(p.current());
        assertEquals("client/v1/proxies/5/fingerprint-profiles", path(f.call(0)));
        ApiException e =
                assertThrows(ApiException.class, () -> f.client.client().fingerprintProfiles(5));
        assertEquals(400, e.getStatus());
        assertEquals("Provider doesn't support fingerprint.", e.getMessage());
    }

    @Test
    void setFingerprintPutsTheValueOrNull() {
        Fake f = Fake.client().reply(204, null).reply(204, null);
        f.client.client().setFingerprint(5, "Linux");
        f.client.client().setFingerprint(5, null);
        for (Transport.Request call : f.calls) {
            assertEquals("PUT", call.method());
            assertEquals("client/v1/proxies/5/fingerprint", path(call));
        }
        assertEquals(parse("{\"fingerprint\":\"Linux\"}"), body(f.call(0)));
        assertEquals(parse("{\"fingerprint\":null}"), body(f.call(1)));
    }

    @Test
    void rotateGetsClientV1RotateTokenWithoutABearerTokenAcceptsRotateIpUrl() {
        String token = "x".repeat(64);
        Fake f = Fake.client()
                .reply(202, fixture("get_api_client_v1_rotate_flow_202"))
                .reply(202, fixture("get_api_client_v1_rotate_flow_202"))
                .reply(422, fixture("get_api_client_v1_rotate_anon_422"));
        f.client.client().rotate(token);
        f.client
                .client()
                .rotate(parse(PROXY).getAsJsonObject().get("rotate_ip_url").getAsString());
        for (Transport.Request call : f.calls) {
            assertEquals("GET", call.method());
            assertEquals("client/v1/rotate", path(call));
            assertEquals(List.of("token=" + token), query(call));
            assertFalse(call.headers().containsKey("Authorization"));
        }
        ValidationException e =
                assertThrows(ValidationException.class, () -> f.client.client().rotate(""));
        assertEquals(422, e.getStatus());
        assertEquals(List.of(), query(f.call(2)));
    }
}
