package ru.onlinesim.onlineproxy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Proxy filters. Immutable: every setter returns a copy. Every list: unset or empty = any value.
 *
 * <pre>{@code
 * ProxyFilter de = ProxyFilter.create().geoCountry("DE").type("private").cityRotation(true);
 * }</pre>
 *
 * <p>{@code cityRotation} applies to purchases, subscriptions, deferred orders, {@code sale().pools} and
 * {@code sale().offer}; {@code client().filters} and {@code client().tariffs} do not take it and drop it.
 * {@code sale().offer} takes a single {@code type} as its own argument and ignores the {@code type} list here.
 */
public final class ProxyFilter {
    private static final ProxyFilter EMPTY = new ProxyFilter(new LinkedHashMap<>(), null);
    private static final String[] KEYS = {"geo_country", "geo_region", "geo_city", "geo_operator", "type", "protocol"};

    /** Wire key → values, in {@link #KEYS} order; only non-empty lists. */
    private final Map<String, List<String>> lists;

    private final Boolean cityRotation;

    private ProxyFilter(Map<String, List<String>> lists, Boolean cityRotation) {
        this.lists = lists;
        this.cityRotation = cityRotation;
    }

    /** @return an empty filter (any proxy) */
    public static ProxyFilter create() {
        return EMPTY;
    }

    /**
     * @param countries uppercase ISO 3166-1 alpha-2 codes ({@code geo_country})
     * @return a copy with the list set
     */
    public ProxyFilter geoCountry(String... countries) {
        return with("geo_country", countries);
    }

    /**
     * @param regions region names ({@code geo_region})
     * @return a copy with the list set
     */
    public ProxyFilter geoRegion(String... regions) {
        return with("geo_region", regions);
    }

    /**
     * @param cities city names ({@code geo_city})
     * @return a copy with the list set
     */
    public ProxyFilter geoCity(String... cities) {
        return with("geo_city", cities);
    }

    /**
     * @param operators mobile operator names ({@code geo_operator})
     * @return a copy with the list set
     */
    public ProxyFilter geoOperator(String... operators) {
        return with("geo_operator", operators);
    }

    /**
     * @param types {@code private} and/or {@code shared}
     * @return a copy with the list set
     */
    public ProxyFilter type(String... types) {
        return with("type", types);
    }

    /**
     * @param protocols {@code http} and/or {@code socks5}
     * @return a copy with the list set
     */
    public ProxyFilter protocol(String... protocols) {
        return with("protocol", protocols);
    }

    /**
     * @param cityRotation {@code true} — only proxies with server rotation within the city; {@code null} — unset
     * @return a copy with the flag set
     */
    public ProxyFilter cityRotation(Boolean cityRotation) {
        return new ProxyFilter(lists, cityRotation);
    }

    /** @return wire key ({@code geo_country}, …) → values; only non-empty lists (unmodifiable) */
    public Map<String, List<String>> lists() {
        return Collections.unmodifiableMap(lists);
    }

    /** @return the city rotation flag, {@code null} when unset */
    public Boolean cityRotation() {
        return cityRotation;
    }

    private ProxyFilter with(String key, String... values) {
        Map<String, List<String>> copy = new LinkedHashMap<>();
        for (String k : KEYS) {
            List<String> v = k.equals(key) ? Arrays.asList(values.clone()) : lists.get(k);
            if (v != null && !v.isEmpty()) copy.put(k, Collections.unmodifiableList(new ArrayList<>(v)));
        }
        return new ProxyFilter(copy, cityRotation);
    }

    /** Query form: {@code geo_country → [..]} (encoded as {@code geo_country[]}), plus {@code city_rotation} if asked. */
    static Map<String, Object> query(ProxyFilter f, boolean withCityRotation) {
        Map<String, Object> q = new LinkedHashMap<>();
        if (f == null) return q;
        q.putAll(f.lists);
        if (withCityRotation && f.cityRotation != null) q.put("city_rotation", f.cityRotation);
        return q;
    }

    /** JSON body form; {@code null} when the filter is empty (then {@code filters} is omitted). */
    static JsonObject body(ProxyFilter f) {
        if (f == null || (f.lists.isEmpty() && f.cityRotation == null)) return null;
        JsonObject out = new JsonObject();
        f.lists.forEach((k, values) -> {
            JsonArray a = new JsonArray();
            values.forEach(a::add);
            out.add(k, a);
        });
        if (f.cityRotation != null) out.addProperty("city_rotation", f.cityRotation);
        return out;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ProxyFilter
                && lists.equals(((ProxyFilter) o).lists)
                && Objects.equals(cityRotation, ((ProxyFilter) o).cityRotation);
    }

    @Override
    public int hashCode() {
        return Objects.hash(lists, cityRotation);
    }

    @Override
    public String toString() {
        return "ProxyFilter" + lists + (cityRotation == null ? "" : " city_rotation=" + cityRotation);
    }
}
