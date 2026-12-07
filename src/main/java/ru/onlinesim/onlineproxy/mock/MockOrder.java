package ru.onlinesim.onlineproxy.mock;

import java.time.Instant;
import java.util.List;

/**
 * A bought proxy (order) of {@link MockOnlineProxy}. {@link MockOnlineProxy#orders()} returns snapshots: later
 * changes of the mock do not show in them.
 */
public final class MockOrder {
    long id;
    long proxyId;
    String country;
    String region;
    String city;
    String operator;
    String type;
    String protocol;
    List<String> protocols;
    String login;
    String password;
    String host;
    int port;
    String token;
    boolean cityRotation;
    int rotateIpFreq;
    int rotateCityFreq;
    String fingerprint;
    /** Cents. */
    long price;

    int period;
    /** Periods of the offer, for {@code prolong_period} validation. */
    List<Integer> periods;

    Integer prolongPeriod;
    Long batchOrderId;
    /** Seconds since the Unix epoch. */
    long startAt;

    long stopAt;
    long updatedAt;
    /** Last {@code rotate?token=} (120 s window), {@code orders/{id}/rotate} (60 s), {@code rotate-city} (180 s). */
    Long rotatedByTokenAt;

    Long rotatedByOrderAt;
    Long rotatedCityAt;
    int protocolChanges;

    MockOrder() {}

    MockOrder copy() {
        MockOrder c = new MockOrder();
        c.id = id;
        c.proxyId = proxyId;
        c.country = country;
        c.region = region;
        c.city = city;
        c.operator = operator;
        c.type = type;
        c.protocol = protocol;
        c.protocols = protocols;
        c.login = login;
        c.password = password;
        c.host = host;
        c.port = port;
        c.token = token;
        c.cityRotation = cityRotation;
        c.rotateIpFreq = rotateIpFreq;
        c.rotateCityFreq = rotateCityFreq;
        c.fingerprint = fingerprint;
        c.price = price;
        c.period = period;
        c.periods = periods;
        c.prolongPeriod = prolongPeriod;
        c.batchOrderId = batchOrderId;
        c.startAt = startAt;
        c.stopAt = stopAt;
        c.updatedAt = updatedAt;
        c.rotatedByTokenAt = rotatedByTokenAt;
        c.rotatedByOrderAt = rotatedByOrderAt;
        c.rotatedCityAt = rotatedCityAt;
        c.protocolChanges = protocolChanges;
        return c;
    }

    /** @return order id (= Client API proxy id) */
    public long id() {
        return id;
    }

    /** @return proxy id of {@code orders().list()} {@code proxy.id} */
    public long proxyId() {
        return proxyId;
    }

    /** @return ISO 3166-1 alpha-2 */
    public String country() {
        return country;
    }

    public String region() {
        return region;
    }

    public String city() {
        return city;
    }

    public String operator() {
        return operator;
    }

    /** @return {@code private} or {@code shared} */
    public String type() {
        return type;
    }

    /** @return the current protocol */
    public String protocol() {
        return protocol;
    }

    public String login() {
        return login;
    }

    public String password() {
        return password;
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    /** @return the 64-character rotation token of {@code rotate_ip_url} */
    public String token() {
        return token;
    }

    public boolean cityRotation() {
        return cityRotation;
    }

    public int rotateIpFreq() {
        return rotateIpFreq;
    }

    public int rotateCityFreq() {
        return rotateCityFreq;
    }

    /** @return the TCP-fingerprint profile, {@code null} — the default */
    public String fingerprint() {
        return fingerprint;
    }

    /** @return the price paid, USD decimal string */
    public String price() {
        return MockState.fromCents(price);
    }

    /** @return days */
    public int period() {
        return period;
    }

    /** @return auto-renewal period, days; {@code null} — off */
    public Integer prolongPeriod() {
        return prolongPeriod;
    }

    /** @return the batch order that bought it, or {@code null} */
    public Long batchOrderId() {
        return batchOrderId;
    }

    /** @return start, mock clock */
    public Instant startAt() {
        return Instant.ofEpochSecond(startAt);
    }

    /** @return end, mock clock */
    public Instant stopAt() {
        return Instant.ofEpochSecond(stopAt);
    }

    @Override
    public String toString() {
        return "MockOrder{" + id + ", " + country + "/" + type + ", " + protocol + "://" + host + ":" + port + ", "
                + price() + " USD, " + period + " d}";
    }
}
