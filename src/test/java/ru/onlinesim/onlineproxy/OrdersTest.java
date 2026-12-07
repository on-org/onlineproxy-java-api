package ru.onlinesim.onlineproxy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static ru.onlinesim.onlineproxy.Fake.body;
import static ru.onlinesim.onlineproxy.Fake.fixture;
import static ru.onlinesim.onlineproxy.Fake.parse;
import static ru.onlinesim.onlineproxy.Fake.path;
import static ru.onlinesim.onlineproxy.Fake.query;

import com.google.gson.JsonElement;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** {@code client.orders()} through a fake transport with the captures as answers. */
class OrdersTest {
    private static final String RECOVERY = "{\"id\":7,\"order_id\":3122,\"replace_allowed\":false,\"state\":\"new\","
            + "\"precheck\":null,\"reboot\":null,\"postcheck\":null,\"replace\":null,\"replace_changes\":null,"
            + "\"status\":null,\"ticket_id\":null,\"available_in\":0,\"created_at\":\"2026-12-07T11:59:44.000000Z\","
            + "\"updated_at\":\"2026-12-07T11:59:44.000000Z\"}";

    @Test
    void listGetsV1OrdersBuyerThePaginatorIsReturnedWhole() {
        String json = fixture("get_api_v1_orders_buyer_200");
        Fake f = Fake.client().json(json).json(json);
        Page<BuyerOrder> page = f.client.orders().list();
        assertEquals(parse(json), parse(page.toString()));
        BuyerOrder first = page.data().get(0);
        assertEquals(3122, first.id());
        assertEquals(17836, first.proxy().id());
        assertNull(first.proxy().hostname());
        assertNull(first.cashback());
        assertEquals("0.50", first.bonus());
        assertNull(page.links().next());
        assertEquals(15, page.meta().perPage());
        assertEquals("v1/orders/buyer", path(f.call(0)));
        f.client.orders().list("2026-12-01T00:00:00Z", "2026-12-31T00:00:00Z", 2);
        assertEquals(List.of(), query(f.call(0)));
        assertEquals(List.of("from=2026-12-01T00:00:00Z", "to=2026-12-31T00:00:00Z", "page=2"), query(f.call(1)));
    }

    @Test
    void updatePutsV1OrdersIdProlongPeriodNullIsSent() {
        String json = fixture("put_api_v1_orders_order_flow_200");
        Fake f = Fake.client().json(json).json(json);
        Order order = f.client
                .orders()
                .update(
                        3122,
                        OrderUpdate.create().rotateIpFreq(5).rotateCityFreq(0).prolongPeriod(7));
        assertEquals(parse(json).getAsJsonObject().get("data"), parse(order.toString()));
        assertEquals("PUT", f.call(0).method());
        assertEquals("v1/orders/3122", path(f.call(0)));
        assertEquals(parse("{\"rotate_ip_freq\":5,\"rotate_city_freq\":0,\"prolong_period\":7}"), body(f.call(0)));
        f.client.orders().update(3122, OrderUpdate.create().prolongPeriod(null));
        assertEquals(parse("{\"prolong_period\":null}"), body(f.call(1)));
    }

    @Test
    void rotatePostsV1OrdersIdRotate() {
        Fake f = Fake.client().reply(202, fixture("post_api_v1_orders_order_rotate_flow_202"));
        assertEquals(60, f.client.orders().rotate(3122).rotateIpAvailableIn());
        assertEquals("POST", f.last().method());
        assertEquals("v1/orders/3122/rotate", path(f.last()));
    }

    @Test
    void credentialsGetsUnwrapped404IsNotFound() {
        Fake f = Fake.client()
                .json(fixture("get_api_v1_orders_order_credentials_flow_200"))
                .reply(404, fixture("get_api_v1_orders_order_credentials_404"));
        assertEquals(
                parse("{\"protocol\":\"socks5\",\"host\":\"192.0.2.10\",\"port\":28630,\"login\":\"user123\","
                        + "\"password\":\"pass123\"}"),
                parse(f.client.orders().credentials(3122).toString()));
        assertEquals("v1/orders/3122/credentials", path(f.call(0)));
        assertThrows(NotFoundException.class, () -> f.client.orders().credentials(1));
    }

    @Test
    void externalIpGetsV1OrdersIdExternalIp() {
        Fake f = Fake.client().json("{\"ip\":\"203.0.113.10\"}");
        assertEquals("203.0.113.10", f.client.orders().externalIp(3122).ip());
        assertEquals("v1/orders/3122/external-ip", path(f.last()));
    }

    @Test
    void vpnConfigReturnsContentTypeFileNameAndBytes() {
        Fake f = Fake.client()
                .reply(
                        200,
                        "client\ndev tun\n",
                        Map.of(
                                "Content-Type", "text/plain; charset=UTF-8",
                                "Content-Disposition", "attachment; filename=\"config.ovpn\""));
        VpnConfig file = f.client.orders().vpnConfig(3122);
        assertEquals("v1/orders/3122/vpn-config", path(f.last()));
        assertEquals("application/json", f.last().headers().get("Accept"));
        assertEquals("text/plain", file.contentType());
        assertEquals("config.ovpn", file.filename());
        assertEquals("client\ndev tun\n", new String(file.bytes(), StandardCharsets.UTF_8));
    }

    @Test
    void vpnConfigAZipIsReturnedByteForByteAJsonErrorMapsAsUsual() {
        byte[] zip = {0x50, 0x4b, 0x03, 0x04, (byte) 0xff, 0x00};
        Fake f = Fake.client()
                .reply(new Transport.Response(
                        200,
                        Map.of(
                                "content-type", "application/zip",
                                "content-disposition", "attachment; filename=\"ovpn-config.zip\""),
                        zip))
                .reply(404, fixture("get_api_v1_orders_order_vpn-config_404"))
                .reply(200, "x");
        VpnConfig file = f.client.orders().vpnConfig(1);
        assertEquals("application/zip", file.contentType());
        assertEquals("ovpn-config.zip", file.filename());
        assertArrayEquals(zip, file.bytes());
        assertEquals(
                "Order not found.",
                assertThrows(NotFoundException.class, () -> f.client.orders().vpnConfig(2))
                        .getMessage());
        VpnConfig bare = f.client.orders().vpnConfig(3);
        assertEquals("application/octet-stream", bare.contentType());
        assertNull(bare.filename());
    }

    @Test
    void changeProtocolPostsV1OrdersIdProtocolChange() {
        String change = "{\"id\":1,\"order_id\":3122,\"changes\":{\"protocol\":{\"from\":\"socks5\",\"to\":\"http\"},"
                + "\"port\":{\"from\":28630,\"to\":28631}},\"created_at\":\"x\",\"updated_at\":\"x\"}";
        Fake f = Fake.client().reply(201, "{\"data\":" + change + "}");
        ProtocolChange c = f.client.orders().changeProtocol(3122, "http");
        assertEquals("http", c.changes().get("protocol").to());
        assertEquals("28631", c.changes().get("port").to());
        assertEquals("v1/orders/3122/protocol-change", path(f.last()));
        assertEquals(parse("{\"protocol\":\"http\"}"), body(f.last()));
    }

    @Test
    void recoverPostsV1OrdersIdRecover() {
        Fake f = Fake.client().reply(201, "{\"data\":" + RECOVERY + "}");
        assertEquals(
                parse(RECOVERY), parse(f.client.orders().recover(3122, false).toString()));
        assertEquals("v1/orders/3122/recover", path(f.last()));
        assertEquals(parse("{\"replace_allowed\":false}"), body(f.last()));
    }

    @Test
    void recoveryGetsV1ProxyRecoveriesIdReplaceChangesEmptyArrayIsAnEmptyMap() {
        JsonElement replaced = parse(RECOVERY);
        replaced.getAsJsonObject().add("replace_changes", parse("[]"));
        Fake f = Fake.client().json("{\"data\":" + RECOVERY + "}").json("{\"data\":" + replaced + "}");
        ProxyRecovery r = f.client.orders().recovery(7);
        assertEquals(parse(RECOVERY), parse(r.toString()));
        assertNull(r.replaceChanges());
        assertEquals("GET", f.call(0).method());
        assertEquals("v1/proxy-recoveries/7", path(f.call(0)));
        assertEquals(Map.of(), f.client.orders().recovery(7).replaceChanges());
    }

    @Test
    void feedbackPostsV1OrdersIdFeedback422FromTheCapture() {
        String fb = "{\"id\":1,\"order_id\":3122,\"rating\":true,\"review\":\"Works fine\",\"created_at\":\"x\","
                + "\"updated_at\":\"x\"}";
        Fake f = Fake.client()
                .reply(201, "{\"data\":" + fb + "}")
                .reply(422, fixture("post_api_v1_orders_order_feedback_flow_422"));
        assertEquals(
                parse(fb),
                parse(f.client.orders().feedback(3122, true, "Works fine").toString()));
        assertEquals("v1/orders/3122/feedback", path(f.call(0)));
        assertEquals(parse("{\"rating\":true,\"review\":\"Works fine\"}"), body(f.call(0)));
        ValidationException e =
                assertThrows(ValidationException.class, () -> f.client.orders().feedback(3122, null, null));
        assertEquals(
                List.of("The rating field must be true or false."),
                e.getErrors().get("rating"));
        assertEquals(parse("{}"), body(f.call(1)));
    }
}
