package ru.onlinesim.onlineproxy.mock;

import com.google.gson.JsonObject;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * State of the mock backend: the single owner of everything the fake API remembers — balance, offers, orders (=
 * proxies) with their rotation times and fingerprints, recoveries, deferred orders, batch orders, subscriptions,
 * feedback, the failure queue, the request log, the id counter and the clock. Handlers ({@link Handlers}) read and
 * change it only through this object; {@link MockOnlineProxy} serialises access to it.
 *
 * <p>Deterministic: ids, logins, ports and rotation tokens come from one counter; time is a fixed epoch moved only by
 * {@code advanceClock}. Money is kept in integer cents.
 */
final class MockState {
    static final long MOCK_USER_ID = 1;
    static final List<Integer> PERIODS = List.of(1, 7, 14, 30);
    static final List<String> FINGERPRINTS =
            List.of("Windows 7", "Windows", "Linux", "MacOS X", "Android", "iOS (low speed!)");

    private static final Pattern MONEY = Pattern.compile("^(-?)(\\d+)(?:\\.(\\d{1,2}))?$");
    private static final DateTimeFormatter ISO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'.000000Z'").withZone(ZoneOffset.UTC);

    final String apiKey;
    private final long startBalance;
    private final List<MockOffer> startOffers;
    private final long startClock;

    /** Cents. */
    long balance;

    final List<MockOffer> offers = new ArrayList<>();
    final Map<Long, MockOrder> orders = new LinkedHashMap<>();
    final Map<Long, Recovery> recoveries = new LinkedHashMap<>();
    /** Order id → its feedback. */
    final Map<Long, Feedback> feedback = new LinkedHashMap<>();

    final List<Deferred> deferred = new ArrayList<>();
    final List<Subscription> subscriptions = new ArrayList<>();
    /** Batch orders: id → created at. */
    final Map<Long, Long> batches = new LinkedHashMap<>();

    final List<MockRequest> requests = new ArrayList<>();
    final List<Failure> failures = new ArrayList<>();
    /** Source of every id, login, port and token. */
    private long seq;
    /** Seconds since the Unix epoch. */
    long now;

    MockState(MockOptions options) {
        this.apiKey = options.apiKey();
        this.startBalance = toCents(options.balance());
        this.startOffers = options.offers();
        this.startClock = options.clock().getEpochSecond();
        reset();
    }

    void reset() {
        balance = startBalance;
        offers.clear();
        startOffers.forEach(o -> offers.add(o.copy()));
        orders.clear();
        recoveries.clear();
        feedback.clear();
        deferred.clear();
        subscriptions.clear();
        batches.clear();
        requests.clear();
        failures.clear();
        seq = 0;
        now = startClock;
    }

    long nextId() {
        return ++seq;
    }

    /** Remove and return the first queued failure that applies to {@code path}; {@code null} when none does. */
    Failure takeFailure(String path) {
        for (Iterator<Failure> it = failures.iterator(); it.hasNext(); ) {
            Failure f = it.next();
            if (f.path == null || f.path.equals(path)) {
                it.remove();
                return f;
            }
        }
        return null;
    }

    /** Whether the order is running now (not expired). */
    boolean active(MockOrder order) {
        return order.stopAt > now;
    }

    /** Buy one proxy of {@code offer} for {@code period} at {@code price} cents: stock −1, balance −price. */
    MockOrder buy(MockOffer offer, int period, long price, String protocol, Long batchOrderId) {
        long id = nextId();
        offer.stock--;
        balance -= price;
        MockOrder o = new MockOrder();
        o.id = id;
        o.proxyId = 10_000 + id;
        o.country = offer.country();
        o.region = offer.region();
        o.city = offer.city();
        o.operator = offer.operator();
        o.type = offer.type();
        o.protocol = protocol;
        o.protocols = offer.protocol();
        o.login = "user" + id;
        o.password = "pass" + id;
        o.host = "proxy" + id + ".mock.invalid";
        o.port = (int) (10_000 + id);
        o.token = "t" + String.format("%063d", id);
        o.cityRotation = offer.cityRotation();
        o.price = price;
        o.period = period;
        List<Integer> periods = new ArrayList<>();
        for (int p : PERIODS) if (offer.prices().containsKey(p)) periods.add(p);
        o.periods = List.copyOf(periods);
        o.batchOrderId = batchOrderId;
        o.startAt = now;
        o.stopAt = now + period * 86_400L;
        o.updatedAt = now;
        orders.put(id, o);
        return o;
    }

    /** {@code "2.50"} → 250. Only plain decimals with at most 2 fraction digits; anything else is {@code null}. */
    static Long toCents(String money) {
        if (money == null) return null;
        Matcher m = MONEY.matcher(money);
        if (!m.matches() || m.group(2).length() > 15) return null;
        String frac = m.group(3) == null ? "" : m.group(3);
        long cents = Long.parseLong(m.group(2)) * 100 + Long.parseLong((frac + "00").substring(0, 2));
        return m.group(1).isEmpty() ? cents : -cents;
    }

    /** 250 → {@code "2.50"}. */
    static String fromCents(long cents) {
        String sign = cents < 0 ? "-" : "";
        long abs = Math.abs(cents);
        return sign + abs / 100 + "." + String.format("%02d", abs % 100);
    }

    /** {@code YYYY-MM-DDTHH:MM:SS.000000Z}, the form the backend sends. */
    static String iso(long seconds) {
        return ISO.format(Instant.ofEpochSecond(seconds));
    }

    /** A queued failure: the next matching request answers {@code status} with {@code body}, or a non-JSON body. */
    static final class Failure {
        final int status;
        final String body;
        final String path;
        final boolean transport;

        Failure(int status, String body, String path, boolean transport) {
            this.status = status;
            this.body = body;
            this.path = path;
            this.transport = transport;
        }
    }

    static final class Recovery {
        final long id;
        final long orderId;
        final boolean replaceAllowed;
        final long at;

        Recovery(long id, long orderId, boolean replaceAllowed, long at) {
            this.id = id;
            this.orderId = orderId;
            this.replaceAllowed = replaceAllowed;
            this.at = at;
        }
    }

    static final class Feedback {
        final long id;
        final long orderId;
        Boolean rating;
        String review;
        final long createdAt;
        long updatedAt;

        Feedback(long id, long orderId, long at) {
            this.id = id;
            this.orderId = orderId;
            this.createdAt = at;
            this.updatedAt = at;
        }
    }

    static final class Deferred {
        final long id;
        final JsonObject filters;
        final int period;
        final long price;
        final long at;

        Deferred(long id, JsonObject filters, int period, long price, long at) {
            this.id = id;
            this.filters = filters;
            this.period = period;
            this.price = price;
            this.at = at;
        }
    }

    static final class Subscription {
        final long id;
        final String email;
        final JsonObject filters;
        final Integer period;
        final long at;

        Subscription(long id, String email, JsonObject filters, Integer period, long at) {
            this.id = id;
            this.email = email;
            this.filters = filters;
            this.period = period;
            this.at = at;
        }
    }
}
