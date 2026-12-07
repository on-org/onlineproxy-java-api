package ru.onlinesim.onlineproxy.mock;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * What {@link MockOnlineProxy} sells: one offer per country and type. Immutable for callers: {@link #region(String)}
 * and {@link #cityRotation(boolean)} return copies; the mock keeps its own copy whose stock changes.
 *
 * <pre>{@code
 * new MockOffer("FR", "shared", "Orange", "Paris", List.of("http"), Map.of(14, "0.40"), 1);
 * }</pre>
 */
public final class MockOffer {
    private final String country;
    private final String type;
    private final String operator;
    private final String city;
    private final String region;
    private final List<String> protocol;
    private final Map<Integer, String> prices;
    private final Boolean cityRotation;
    /** Changed by the mock on purchases and {@link MockOnlineProxy#setStock}. */
    int stock;

    /**
     * @param country  ISO 3166-1 alpha-2
     * @param type     {@code private} or {@code shared}
     * @param operator mobile operator name
     * @param city     city name (also the region unless {@link #region(String)} is set)
     * @param protocol protocols, e.g. {@code [http, socks5]}; a purchase gets the first one the filter allows
     * @param prices   period (days: 1, 7, 14, 30) → price of one proxy, USD decimal string ({@code "2.50"})
     * @param stock    proxies on sale
     */
    public MockOffer(
            String country,
            String type,
            String operator,
            String city,
            List<String> protocol,
            Map<Integer, String> prices,
            int stock) {
        this(country, type, operator, city, null, protocol, prices, null, stock);
    }

    private MockOffer(
            String country,
            String type,
            String operator,
            String city,
            String region,
            List<String> protocol,
            Map<Integer, String> prices,
            Boolean cityRotation,
            int stock) {
        this.country = Objects.requireNonNull(country, "country");
        this.type = Objects.requireNonNull(type, "type");
        this.operator = Objects.requireNonNull(operator, "operator");
        this.city = Objects.requireNonNull(city, "city");
        this.region = region;
        this.protocol = List.copyOf(protocol);
        this.prices = Collections.unmodifiableMap(new TreeMap<>(prices));
        for (String price : this.prices.values()) {
            if (MockState.toCents(price) == null)
                throw new IllegalArgumentException("MockOffer: price must be a decimal string, got " + price);
        }
        this.cityRotation = cityRotation;
        this.stock = stock;
    }

    /**
     * @param region region name, default the city
     * @return a copy with the region set
     */
    public MockOffer region(String region) {
        return new MockOffer(country, type, operator, city, region, protocol, prices, cityRotation, stock);
    }

    /**
     * @param cityRotation server rotation within the city; default {@code true} for private, {@code false} for shared
     * @return a copy with the flag set
     */
    public MockOffer cityRotation(boolean cityRotation) {
        return new MockOffer(country, type, operator, city, region, protocol, prices, cityRotation, stock);
    }

    MockOffer copy() {
        return new MockOffer(country, type, operator, city, region, protocol, prices, cityRotation, stock);
    }

    /** @return ISO 3166-1 alpha-2 */
    public String country() {
        return country;
    }

    /** @return {@code private} or {@code shared} */
    public String type() {
        return type;
    }

    /** @return operator name */
    public String operator() {
        return operator;
    }

    /** @return city name */
    public String city() {
        return city;
    }

    /** @return region name (the city unless set) */
    public String region() {
        return region != null ? region : city;
    }

    /** @return protocols (unmodifiable) */
    public List<String> protocol() {
        return protocol;
    }

    /** @return period (days, ascending) → price, USD decimal string (unmodifiable) */
    public Map<Integer, String> prices() {
        return prices;
    }

    /** @return proxies on sale */
    public int stock() {
        return stock;
    }

    /** @return whether the offer has server rotation within the city */
    public boolean cityRotation() {
        return cityRotation != null ? cityRotation : type.equals("private");
    }

    @Override
    public String toString() {
        return "MockOffer{" + country + "/" + type + ", " + operator + ", " + city + ", " + protocol + ", " + prices
                + ", stock " + stock + "}";
    }
}
