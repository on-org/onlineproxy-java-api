package ru.onlinesim.onlineproxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static ru.onlinesim.onlineproxy.Fake.body;
import static ru.onlinesim.onlineproxy.Fake.fixture;
import static ru.onlinesim.onlineproxy.Fake.parse;
import static ru.onlinesim.onlineproxy.Fake.path;
import static ru.onlinesim.onlineproxy.Fake.query;

import com.google.gson.JsonElement;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** {@code client.sale()} through a fake transport with the captures as answers. */
class SaleTest {
    private static final JsonElement ORDER =
            parse(fixture("put_api_v1_orders_order_flow_200")).getAsJsonObject().get("data");
    private static final String SALE_FILTERS = "{\"geo_country\":[\"DE\"],\"geo_region\":[],\"geo_city\":[],"
            + "\"geo_operator\":[],\"type\":[\"private\"],\"protocol\":[],\"city_rotation\":false}";

    @Test
    void catalogGetsV1SaleCatalogWithoutABearerTokenNoDataWrapper() {
        String json = fixture("get_api_v1_sale_catalog_anon_200");
        Fake f = Fake.client().json(json);
        List<CatalogItem> catalog = f.client.sale().catalog();
        assertEquals(parse(json), parse(catalog.toString()));
        assertEquals(
                List.of(1, 7, 30),
                catalog.get(0).periods().stream()
                        .map(CatalogItem.Period::period)
                        .collect(Collectors.toList()));
        assertEquals("v1/sale/catalog", path(f.last()));
        assertFalse(f.last().headers().containsKey("Authorization"));
    }

    @Test
    void countriesGetsV1SaleCountriesWithoutATokenUnwrapped() {
        Fake f = Fake.client().json(fixture("get_api_v1_sale_countries_anon_200"));
        assertEquals(List.of("AD", "AE", "AF"), f.client.sale().countries());
        assertEquals("v1/sale/countries", path(f.last()));
        assertFalse(f.last().headers().containsKey("Authorization"));
    }

    @Test
    void poolsGetsV1SalePoolsWithFiltersPeriodAndCityRotation() {
        Fake f = Fake.client().json(fixture("get_api_v1_sale_pools_200"));
        List<Pool> pools = f.client
                .sale()
                .pools(ProxyFilter.create().type("shared", "private").cityRotation(true), 1);
        assertEquals(
                parse(
                        "{\"filters\":{\"geo_country\":\"US\",\"type\":\"private\"},\"count\":2,\"price\":\"4.00\",\"period\":1}"),
                parse(pools.get(2).toString()));
        assertEquals("Bearer test-key", f.last().headers().get("Authorization"));
        assertEquals(List.of("type[]=shared", "type[]=private", "period=1", "city_rotation=1"), query(f.last()));
    }

    @Test
    void offerGetsV1SaleOfferFiltersNestedTypeSingle() {
        String json = fixture("get_api_v1_sale_offer_200");
        Fake f = Fake.client().json(json);
        Offer offer = f.client.sale().offer("shared", ProxyFilter.create().geoCity("Kyiv"), 7, "3.25", 1);
        assertEquals(parse(json), parse(offer.toString()));
        assertEquals(List.of(3), offer.rotate().freq());
        assertFalse(offer.rotate().configurable());
        assertEquals("v1/sale/offer", path(f.last()));
        assertEquals(
                List.of("filters[geo_city][]=Kyiv", "filters[type]=shared", "period=7", "price=3.25", "count=1"),
                query(f.last()));
    }

    @Test
    void offerIgnoresTheTypeListOfTheFilter() {
        Fake f = Fake.client().json(fixture("get_api_v1_sale_offer_200"));
        f.client.sale().offer("private", ProxyFilter.create().type("shared"), 1, "1.00", 1);
        assertEquals(List.of("filters[type]=private", "period=1", "price=1.00", "count=1"), query(f.last()));
    }

    @Test
    void orderManyPostsV1SaleOrderUnwrappedOrder() {
        String wrapped = "{\"data\":" + ORDER + "}";
        Fake f = Fake.client().reply(201, wrapped).reply(201, wrapped);
        Order order = f.client.sale().orderMany(ProxyFilter.create().geoCountry("DE"), 1, "2.50");
        assertEquals(ORDER, parse(order.toString()));
        assertEquals("POST", f.call(0).method());
        assertEquals("v1/sale/order", path(f.call(0)));
        assertEquals(
                parse("{\"filters\":{\"geo_country\":[\"DE\"]},\"period\":1,\"price\":\"2.50\"}"), body(f.call(0)));
        f.client.sale().orderMany(ProxyFilter.create().type("private"), 7, "1.00", 9L, "shop1");
        assertEquals(
                parse("{\"filters\":{\"type\":[\"private\"]},\"period\":7,\"price\":\"1.00\",\"proxy_id\":9,"
                        + "\"referrer_shop_id\":\"shop1\"}"),
                body(f.call(1)));
    }

    @Test
    void batchOrderPostsV1SaleBatchOrder() {
        String batch = "{\"id\":4,\"user_id\":1,\"filters\":" + SALE_FILTERS + ",\"period\":7,\"price\":\"12.00\","
                + "\"count\":3,\"status\":\"new\",\"created_at\":\"x\",\"updated_at\":\"x\"}";
        Fake f = Fake.client().reply(201, "{\"data\":" + batch + "}");
        BatchOrder b = f.client.sale().batchOrder(ProxyFilter.create().geoCountry("DE"), 7, "12.00", 3);
        assertEquals(parse(batch), parse(b.toString()));
        assertEquals("v1/sale/batchOrder", path(f.last()));
        assertEquals(
                parse("{\"filters\":{\"geo_country\":[\"DE\"]},\"period\":7,\"price\":\"12.00\",\"count\":3}"),
                body(f.last()));
    }

    @Test
    void subscribePostsV1SaleOrderSubscriptions() {
        String sub = "{\"id\":2,\"user_id\":1,\"email\":\"me@example.com\",\"filters\":" + SALE_FILTERS
                + ",\"period\":null,\"check_at\":null,\"satisfied_at\":null,\"created_at\":\"x\",\"updated_at\":\"x\"}";
        Fake f = Fake.client().reply(201, "{\"data\":" + sub + "}");
        Subscription s = f.client.sale().subscribe(ProxyFilter.create().geoCountry("DE"), "me@example.com");
        assertEquals(parse(sub), parse(s.toString()));
        assertNull(s.period());
        assertEquals("v1/sale/order/subscriptions", path(f.last()));
        assertEquals(parse("{\"filters\":{\"geo_country\":[\"DE\"]},\"email\":\"me@example.com\"}"), body(f.last()));
    }

    @Test
    void deferredOrdersGetsV1DeferredOrdersWithStatusAndRecent() {
        Fake f = Fake.client().json(fixture("get_api_v1_deferred-orders_200")).json("{\"data\":[]}");
        assertEquals(List.of(), f.client.sale().deferredOrders());
        f.client.sale().deferredOrders("pending", true);
        assertEquals("v1/deferred-orders", path(f.call(0)));
        assertEquals(List.of(), query(f.call(0)));
        assertEquals(List.of("status=pending", "recent=1"), query(f.call(1)));
    }

    @Test
    void createDeferredOrderPostsV1DeferredOrders() {
        Fake f = Fake.client().reply(201, "{\"data\":{\"id\":3,\"status\":\"new\",\"price\":\"2.50\"}}");
        DeferredOrder d = f.client.sale().createDeferredOrder(null, 1, "2.50");
        assertEquals(3, d.id());
        assertEquals("new", d.status());
        assertEquals("POST", f.last().method());
        assertEquals("v1/deferred-orders", path(f.last()));
        assertEquals(parse("{\"period\":1,\"price\":\"2.50\"}"), body(f.last()));
    }
}
