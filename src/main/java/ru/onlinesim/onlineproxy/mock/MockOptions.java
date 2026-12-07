package ru.onlinesim.onlineproxy.mock;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Options of {@link MockOnlineProxy}. Immutable: every setter returns a copy.
 *
 * <pre>{@code
 * new MockOnlineProxy(MockOptions.defaults().balance("10.00").clock(Instant.parse("2030-05-01T12:00:00Z")));
 * }</pre>
 */
public final class MockOptions {
    /** 2026-01-01T00:00:00Z. */
    static final Instant EPOCH = Instant.ofEpochSecond(1_767_225_600L);

    private static final List<MockOffer> DEFAULT_OFFERS = List.of(
            new MockOffer(
                            "DE",
                            "private",
                            "Vodafone",
                            "Berlin",
                            List.of("http", "socks5"),
                            Map.of(1, "2.50", 7, "12.00", 30, "40.00"),
                            5)
                    .region("Land Berlin"),
            new MockOffer(
                            "US",
                            "shared",
                            "Verizon",
                            "New York",
                            List.of("http", "socks5"),
                            Map.of(1, "0.90", 7, "5.00", 30, "18.00"),
                            5)
                    .region("New York"));

    private static final MockOptions DEFAULTS = new MockOptions("mock-key", "100.00", DEFAULT_OFFERS, EPOCH);

    private final String apiKey;
    private final String balance;
    private final List<MockOffer> offers;
    private final Instant clock;

    private MockOptions(String apiKey, String balance, List<MockOffer> offers, Instant clock) {
        this.apiKey = apiKey;
        this.balance = balance;
        this.offers = offers;
        this.clock = clock;
    }

    /**
     * Token {@code mock-key}, balance {@code "100.00"}, clock {@code 2026-01-01T00:00:00Z}, offers: DE private
     * (Vodafone, Berlin, http + socks5, {@code {1: "2.50", 7: "12.00", 30: "40.00"}}, stock 5, city rotation) and US
     * shared (Verizon, New York, http + socks5, {@code {1: "0.90", 7: "5.00", 30: "18.00"}}, stock 5).
     *
     * @return the default options
     */
    public static MockOptions defaults() {
        return DEFAULTS;
    }

    /**
     * @param apiKey token the mock accepts as {@code Authorization: Bearer <apiKey>}, default {@code mock-key}
     * @return a copy with the option set
     */
    public MockOptions apiKey(String apiKey) {
        return new MockOptions(Objects.requireNonNull(apiKey, "apiKey"), balance, offers, clock);
    }

    /**
     * @param balance starting balance, USD decimal string, default {@code "100.00"}
     * @return a copy with the option set
     * @throws IllegalArgumentException for anything but a decimal with at most 2 fraction digits
     */
    public MockOptions balance(String balance) {
        if (MockState.toCents(balance) == null)
            throw new IllegalArgumentException("MockOnlineProxy: balance must be a decimal string, got " + balance);
        return new MockOptions(apiKey, balance, offers, clock);
    }

    /**
     * @param offers what is on sale; replaces the defaults
     * @return a copy with the option set
     */
    public MockOptions offers(List<MockOffer> offers) {
        List<MockOffer> copy = new ArrayList<>();
        for (MockOffer o : Objects.requireNonNull(offers, "offers")) copy.add(o.copy());
        return new MockOptions(apiKey, balance, List.copyOf(copy), clock);
    }

    /**
     * @param clock start of the mock clock, default {@code 2026-01-01T00:00:00Z}; moves only with
     *              {@link MockOnlineProxy#advanceClock(long)}
     * @return a copy with the option set
     */
    public MockOptions clock(Instant clock) {
        return new MockOptions(apiKey, balance, offers, Objects.requireNonNull(clock, "clock"));
    }

    /** @return the accepted token */
    public String apiKey() {
        return apiKey;
    }

    /** @return the starting balance, USD decimal string */
    public String balance() {
        return balance;
    }

    /** @return the offers (the mock works on copies) */
    public List<MockOffer> offers() {
        return offers;
    }

    /** @return the start of the mock clock */
    public Instant clock() {
        return clock;
    }
}
