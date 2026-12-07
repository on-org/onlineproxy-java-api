package ru.onlinesim.onlineproxy;

import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.Map;

/** Bought orders ({@code v1/orders}, {@code v1/proxy-recoveries}): {@code client.orders()}. */
public final class OrdersApi {
    private static final Type PAGE =
            TypeToken.getParameterized(Page.class, BuyerOrder.class).getType();

    private final Requester request;

    OrdersApi(Requester request) {
        this.request = request;
    }

    /** @return the first page of your orders, newest first, 15 per page */
    public Page<BuyerOrder> list() {
        return list(null, null, null);
    }

    /**
     * Your orders, newest first, 15 per page. The paginator is returned whole ({@code data}, {@code links},
     * {@code meta}).
     *
     * @param from created at or after (prefer ISO-8601 with an offset; no offset = UTC+3), or {@code null}
     * @param to   created at or before, or {@code null}
     * @param page page number, or {@code null} for the first
     * @return the page
     */
    public Page<BuyerOrder> list(String from, String to, Integer page) {
        return Json.convert(
                request.get("v1/orders/buyer", Requester.query("from", from, "to", to, "page", page)), PAGE);
    }

    /**
     * Changes rotation intervals and auto-renewal; fields left unset keep their values.
     *
     * @param id     order id
     * @param update the changes
     * @return the order
     * @throws ValidationException 422 for an unavailable value
     * @throws ApiException        400 when the order expired
     */
    public Order update(long id, OrderUpdate update) {
        return Json.convert(
                Requester.data(request.send("PUT", "v1/orders/" + Requester.id(id), update.body())), Order.class);
    }

    /**
     * Queues an IP rotation (HTTP 202), once per 60 s per order.
     *
     * @param id order id
     * @return seconds until the next one is allowed
     * @throws RateLimitException within 60 s of the previous one
     */
    public OrderRotation rotate(long id) {
        return Json.convert(
                request.json("POST", "v1/orders/" + Requester.id(id) + "/rotate", Map.of(), null, true),
                OrderRotation.class);
    }

    /**
     * Current connection settings of an active order (10 requests per minute per user).
     *
     * @param id order id
     * @return the credentials
     */
    public Credentials credentials(long id) {
        return Json.convert(
                Requester.data(request.get("v1/orders/" + Requester.id(id) + "/credentials")), Credentials.class);
    }

    /**
     * The IP address seen through the proxy (can take ~10 s).
     *
     * @param id order id
     * @return the IP
     */
    public ExternalIp externalIp(long id) {
        return Json.convert(request.get("v1/orders/" + Requester.id(id) + "/external-ip"), ExternalIp.class);
    }

    /**
     * Downloads the OpenVPN configuration: {@code .ovpn} ({@code text/plain}) or a zip, depending on the provider.
     *
     * @param id order id
     * @return the file
     */
    public VpnConfig vpnConfig(long id) {
        return request.download("v1/orders/" + Requester.id(id) + "/vpn-config");
    }

    /**
     * Switches the proxy to another protocol (at most twice per order). Apply the {@code to} values of
     * {@link ProtocolChange#changes()}.
     *
     * @param id       order id
     * @param protocol {@code http} or {@code socks5}
     * @return the change (HTTP 201)
     */
    public ProtocolChange changeProtocol(long id, String protocol) {
        JsonObject body = new JsonObject();
        body.addProperty("protocol", protocol);
        return Json.convert(
                Requester.data(request.send("POST", "v1/orders/" + Requester.id(id) + "/protocol-change", body)),
                ProtocolChange.class);
    }

    /**
     * Queues a recovery of a non-working private proxy. Poll it with {@link #recovery(long)}.
     *
     * @param id             order id
     * @param replaceAllowed allow replacing the equipment or the proxy (changes the credentials) when a reboot does
     *                       not help
     * @return the recovery (HTTP 201)
     */
    public ProxyRecovery recover(long id, boolean replaceAllowed) {
        JsonObject body = new JsonObject();
        body.addProperty("replace_allowed", replaceAllowed);
        return Json.convert(
                Requester.data(request.send("POST", "v1/orders/" + Requester.id(id) + "/recover", body)),
                ProxyRecovery.class);
    }

    /**
     * A recovery; poll until {@link ProxyRecovery#status()} is not {@code null}.
     *
     * @param recoveryId recovery id
     * @return the recovery
     */
    public ProxyRecovery recovery(long recoveryId) {
        return Json.convert(
                Requester.data(request.get("v1/proxy-recoveries/" + Requester.id(recoveryId))), ProxyRecovery.class);
    }

    /**
     * Creates the order feedback, or updates it ({@code null} fields keep their values).
     *
     * @param id     order id
     * @param rating {@code true} — good, {@code false} — bad, {@code null} — not sent
     * @param review 4–255 characters, or {@code null} — not sent
     * @return the feedback (HTTP 201 when created, 200 when updated)
     */
    public Feedback feedback(long id, Boolean rating, String review) {
        JsonObject body = new JsonObject();
        if (rating != null) body.addProperty("rating", rating);
        if (review != null) body.addProperty("review", review);
        return Json.convert(
                Requester.data(request.send("POST", "v1/orders/" + Requester.id(id) + "/feedback", body)),
                Feedback.class);
    }
}
