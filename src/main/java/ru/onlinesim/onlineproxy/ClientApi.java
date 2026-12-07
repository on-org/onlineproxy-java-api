package ru.onlinesim.onlineproxy;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Client API ({@code client/v1}): {@code client.client()}. */
public final class ClientApi {
    private static final String[] FILTER_KEYS = {
        "geo_country", "geo_region", "geo_city", "geo_operator", "type", "protocol"
    };

    private final Requester request;

    ClientApi(Requester request) {
        this.request = request;
    }

    /** @return account balance in USD */
    public Balance balance() {
        return Json.convert(request.get("client/v1/balance"), Balance.class);
    }

    /** @return filter values of every proxy available for purchase */
    public AvailableFilters filters() {
        return filters(null);
    }

    /**
     * Filter values of proxies available for purchase under {@code filter}. Lists are normalized to lists (the server
     * may send objects with numeric keys).
     *
     * @param filter the filter; {@code cityRotation} is not sent
     * @return the values
     */
    public AvailableFilters filters(ProxyFilter filter) {
        JsonObject res = request.get("client/v1/filters", ProxyFilter.query(filter, false))
                .getAsJsonObject();
        JsonObject normalized = new JsonObject();
        for (String key : FILTER_KEYS) normalized.add(key, Json.values(res.get(key)));
        return Json.convert(normalized, AvailableFilters.class);
    }

    /** @return periods available with their current minimum price; empty when nothing is available */
    public List<Tariff> tariffs() {
        return tariffs(null);
    }

    /**
     * Periods available under {@code filter} with their current minimum price.
     *
     * @param filter the filter; {@code cityRotation} is not sent
     * @return the tariffs; empty when nothing is available
     */
    public List<Tariff> tariffs(ProxyFilter filter) {
        return Json.list(Json.convert(
                request.get("client/v1/tariffs", ProxyFilter.query(filter, false)), Json.listOf(Tariff.class)));
    }

    /**
     * Buys one proxy of any location and charges the balance.
     *
     * @param period days
     * @param price  the current tariff price for {@code period}
     * @return the proxy
     */
    public Proxy order(int period, String price) {
        return order(null, period, price);
    }

    /**
     * Buys one proxy and charges the balance. {@code price} must equal the current tariff price for {@code period}
     * and the same filters. Not idempotent.
     *
     * @param filters the filters, may be {@code null}
     * @param period  days
     * @param price   the current {@link Tariff#price()} for the same filters
     * @return the proxy (HTTP 201)
     * @throws ApiException 400 when nothing matches, the price differs, or the balance is low
     */
    public Proxy order(ProxyFilter filters, int period, String price) {
        JsonObject body = new JsonObject();
        JsonObject f = ProxyFilter.body(filters);
        if (f != null) body.add("filters", f);
        body.addProperty("period", period);
        body.addProperty("price", price);
        return Json.convert(request.send("POST", "client/v1/order", body), Proxy.class);
    }

    /** @return your active proxies; no pagination, no guaranteed order */
    public List<Proxy> proxies() {
        return proxies(null);
    }

    /**
     * Your proxies.
     *
     * @param expired {@code true} — the finished ones, {@code false} — the active ones, {@code null} — not sent
     *                (active)
     * @return the proxies
     */
    public List<Proxy> proxies(Boolean expired) {
        return Json.list(Json.convert(
                request.get("client/v1/proxies", Requester.query("expired", expired)), Json.listOf(Proxy.class)));
    }

    /**
     * One proxy, in any state.
     *
     * @param id proxy (order) id
     * @return the proxy
     * @throws NotFoundException for an unknown id
     */
    public Proxy proxy(long id) {
        return Json.convert(request.get("client/v1/proxies/" + Requester.id(id)), Proxy.class);
    }

    /**
     * Changes the automatic IP / city rotation frequency; {@code 0} disables it. {@code null} keeps a value.
     *
     * @param id             proxy id
     * @param rotateIpFreq   minutes, 0–60, or {@code null}
     * @param rotateCityFreq hours: 0, 2, 8, 12 or 24, or {@code null}
     * @return the updated proxy
     * @throws ValidationException 422 for an out-of-range value or a rotation the proxy does not support
     */
    public Proxy updateProxy(long id, Integer rotateIpFreq, Integer rotateCityFreq) {
        JsonObject body = new JsonObject();
        if (rotateIpFreq != null) body.addProperty("rotate_ip_freq", rotateIpFreq);
        if (rotateCityFreq != null) body.addProperty("rotate_city_freq", rotateCityFreq);
        return Json.convert(request.send("PUT", "client/v1/proxies/" + Requester.id(id), body), Proxy.class);
    }

    /**
     * Queues a change of the proxy server within the city (HTTP 202), once per 180 s per proxy.
     *
     * @param id proxy id
     * @throws RateLimitException within 180 s of the previous one
     */
    public void rotateCity(long id) {
        request.json("POST", "client/v1/proxies/" + Requester.id(id) + "/rotate-city", Map.of(), null, true);
    }

    /**
     * TCP-fingerprint profiles of a private proxy and the current one.
     *
     * @param id proxy id
     * @return the profiles
     * @throws ApiException 400 when the provider does not support fingerprints
     */
    public FingerprintProfiles fingerprintProfiles(long id) {
        return Json.convert(
                request.get("client/v1/proxies/" + Requester.id(id) + "/fingerprint-profiles"),
                FingerprintProfiles.class);
    }

    /**
     * Sets the TCP-fingerprint profile, or resets it to the provider default.
     *
     * @param id    proxy id
     * @param value one of {@link FingerprintProfiles#profiles()}, or {@code null} to reset
     * @throws ValidationException 422 for an unknown profile
     */
    public void setFingerprint(long id, String value) {
        JsonObject body = new JsonObject();
        body.add("fingerprint", value == null ? JsonNull.INSTANCE : new JsonPrimitive(value));
        request.send("PUT", "client/v1/proxies/" + Requester.id(id) + "/fingerprint", body);
    }

    /**
     * Queues an IP rotation by the proxy's rotation token (HTTP 202), once per 120 s per proxy. Sends no bearer
     * token.
     *
     * @param tokenOrUrl the {@code token} of {@link Proxy#rotateIpUrl()}, or the whole URL
     * @throws RateLimitException within 120 s of the previous one
     * @throws ApiException       400 for an unknown or expired token
     */
    public void rotate(String tokenOrUrl) {
        String token = tokenOrUrl == null ? "" : tokenOrUrl;
        String lower = token.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) token = tokenOf(token);
        request.json("GET", "client/v1/rotate", Requester.query("token", token), null, false);
    }

    /** {@code token} query parameter of a rotate URL; empty when absent. */
    private static String tokenOf(String url) {
        String query = URI.create(url).getRawQuery();
        if (query == null) return "";
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=", 2);
            if (URLDecoder.decode(kv[0], StandardCharsets.UTF_8).equals("token"))
                return kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "";
        }
        return "";
    }
}
