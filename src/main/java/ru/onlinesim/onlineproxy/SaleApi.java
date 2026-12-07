package ru.onlinesim.onlineproxy;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Catalog and purchases ({@code v1/sale}, {@code v1/deferred-orders}): {@code client.sale()}. */
public final class SaleApi {
    private final Requester request;

    SaleApi(Requester request) {
        this.request = request;
    }

    /** @return public price overview per country; no token needed */
    public List<CatalogItem> catalog() {
        return Json.list(Json.convert(
                request.json("GET", "v1/sale/catalog", Map.of(), null, false), Json.listOf(CatalogItem.class)));
    }

    /** @return country codes enabled for the catalog, sorted; no token needed. Not a list of countries in stock. */
    public List<String> countries() {
        JsonObject res =
                request.json("GET", "v1/sale/countries", Map.of(), null, false).getAsJsonObject();
        return Json.list(Json.convert(res.get("data"), Json.listOf(String.class)));
    }

    /** @return every sale pool */
    public List<Pool> pools() {
        return pools(null, null);
    }

    /**
     * Sale pools: one item per period, country, type and price, with the stock at that price.
     *
     * @param filter the filter ({@code cityRotation} {@code true} — only offers with city rotation), may be
     *               {@code null}
     * @param period days (1, 7, 14, 30), or {@code null} for every period
     * @return the pools
     */
    public List<Pool> pools(ProxyFilter filter, Integer period) {
        Map<String, Object> q = ProxyFilter.query(filter, false);
        q.put("period", period);
        if (filter != null) q.put("city_rotation", filter.cityRotation());
        return Json.list(Json.convert(Requester.data(request.get("v1/sale/pools", q)), Json.listOf(Pool.class)));
    }

    /**
     * What {@code count} purchases of the pool ({@code type}, {@code period}, {@code price}) would get.
     *
     * @param type    {@code private} or {@code shared}
     * @param filter  more filters, may be {@code null}; its {@code type} list is ignored
     * @param period  days
     * @param price   a pool {@link Pool#price()}
     * @param count   1–10
     * @return the offer
     * @throws ApiException 400 when the pool has fewer than {@code count} proxies
     */
    public Offer offer(String type, ProxyFilter filter, int period, String price, int count) {
        Map<String, Object> filters = ProxyFilter.query(filter, true);
        filters.remove("type");
        filters.put("type", Objects.requireNonNull(type, "type"));
        return Json.convert(
                request.get(
                        "v1/sale/offer",
                        Requester.query("filters", filters, "period", period, "price", price, "count", count)),
                Offer.class);
    }

    /**
     * Buys one proxy from the pool with this {@code period} and {@code price} (bonus balance first, then money).
     * Named for parity with the other SDKs: it buys one proxy.
     *
     * @param filters the filters, may be {@code null}
     * @param period  days
     * @param price   a pool {@link Pool#price()}
     * @return the order (HTTP 201)
     * @throws ApiException 400 {@code Insufficient funds.} / {@code No proxies available to order}; status 200 for a
     *     billing error ({@code {"error": …}})
     */
    public Order orderMany(ProxyFilter filters, int period, String price) {
        return orderMany(filters, period, price, null, null);
    }

    /**
     * Showcase purchase: like {@link #orderMany(ProxyFilter, int, String)} for a seller's proxy.
     *
     * @param filters        the filters, may be {@code null}
     * @param period         days
     * @param price          a pool price
     * @param proxyId        the showcase proxy, together with {@code referrerShopId}; {@code null} — not sent
     * @param referrerShopId the seller's shop; {@code null} — not sent
     * @return the order (HTTP 201)
     */
    public Order orderMany(ProxyFilter filters, int period, String price, Long proxyId, String referrerShopId) {
        JsonObject body = purchase(filters, period, price, proxyId, referrerShopId);
        return Json.convert(Requester.data(request.send("POST", "v1/sale/order", body)), Order.class);
    }

    /**
     * Queues the purchase of {@code count} proxies from one pool; bought by a background job.
     *
     * @param filters the filters, may be {@code null}
     * @param period  days
     * @param price   a pool price
     * @param count   2–10
     * @return the batch order (HTTP 201), {@code status} {@code new}
     */
    public BatchOrder batchOrder(ProxyFilter filters, int period, String price, int count) {
        JsonObject body = purchase(filters, period, price, null, null);
        body.addProperty("count", count);
        return Json.convert(Requester.data(request.send("POST", "v1/sale/batchOrder", body)), BatchOrder.class);
    }

    /**
     * E-mail notification once matching proxies of any period are in stock.
     *
     * @param filters the filters, may be {@code null}
     * @param email   where to send it
     * @return the subscription
     */
    public Subscription subscribe(ProxyFilter filters, String email) {
        return subscribe(filters, null, email);
    }

    /**
     * E-mail notification once matching proxies are in stock. An identical open subscription is returned as is.
     *
     * @param filters the filters, may be {@code null}
     * @param period  days, or {@code null} for any period
     * @param email   where to send it
     * @return the subscription
     * @throws ApiException       400 {@code Proxy in stock}
     * @throws RateLimitException at 25 open subscriptions ({@code retryAfter} {@code null})
     */
    public Subscription subscribe(ProxyFilter filters, Integer period, String email) {
        JsonObject body = new JsonObject();
        JsonObject f = ProxyFilter.body(filters);
        if (f != null) body.add("filters", f);
        if (period != null) body.addProperty("period", period);
        body.addProperty("email", email);
        return Json.convert(
                Requester.data(request.send("POST", "v1/sale/order/subscriptions", body)), Subscription.class);
    }

    /** @return your deferred orders (not paginated) */
    public List<DeferredOrder> deferredOrders() {
        return deferredOrders(null, null);
    }

    /**
     * Your deferred orders (not paginated).
     *
     * @param status {@code new}, {@code pending}, {@code success}, {@code missing}, {@code low_balance},
     *               {@code failed}, {@code expired}, or {@code null} for all
     * @param recent {@code true} — only those updated within the last 30 minutes; {@code null} — not sent
     * @return the deferred orders
     */
    public List<DeferredOrder> deferredOrders(String status, Boolean recent) {
        return Json.list(Json.convert(
                Requester.data(request.get("v1/deferred-orders", Requester.query("status", status, "recent", recent))),
                Json.listOf(DeferredOrder.class)));
    }

    /**
     * Saves a purchase to run after a balance top-up that references it. No debit now.
     *
     * @param filters the filters, may be {@code null}
     * @param period  days
     * @param price   a pool price
     * @return the deferred order (HTTP 201)
     */
    public DeferredOrder createDeferredOrder(ProxyFilter filters, int period, String price) {
        return createDeferredOrder(filters, period, price, null, null);
    }

    /**
     * Showcase variant of {@link #createDeferredOrder(ProxyFilter, int, String)}.
     *
     * @param filters        the filters, may be {@code null}
     * @param period         days
     * @param price          a pool price
     * @param proxyId        the showcase proxy, together with {@code referrerShopId}; {@code null} — not sent
     * @param referrerShopId the seller's shop; {@code null} — not sent
     * @return the deferred order (HTTP 201)
     */
    public DeferredOrder createDeferredOrder(
            ProxyFilter filters, int period, String price, Long proxyId, String referrerShopId) {
        JsonObject body = purchase(filters, period, price, proxyId, referrerShopId);
        return Json.convert(Requester.data(request.send("POST", "v1/deferred-orders", body)), DeferredOrder.class);
    }

    private static JsonObject purchase(
            ProxyFilter filters, int period, String price, Long proxyId, String referrerShopId) {
        JsonObject body = new JsonObject();
        JsonObject f = ProxyFilter.body(filters);
        if (f != null) body.add("filters", f);
        body.addProperty("period", period);
        body.addProperty("price", price);
        if (proxyId != null) body.addProperty("proxy_id", proxyId);
        if (referrerShopId != null) body.addProperty("referrer_shop_id", referrerShopId);
        return body;
    }
}
