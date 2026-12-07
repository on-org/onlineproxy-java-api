package ru.onlinesim.onlineproxy;

import com.google.gson.annotations.SerializedName;
import java.util.Collections;
import java.util.List;

/** A purchased proxy (Client API {@code ProxyResource}). */
public final class Proxy extends Model {
    private long id;
    private String login;
    private String password;
    private String protocol;
    private String host;
    private int port;
    private String geoCountry;
    private String geoCity;
    private String geoOperator;

    @SerializedName("private")
    private boolean isPrivate;

    private String rotateIpUrl;
    private int rotateIpFreq;
    private List<Integer> rotateIpFreqOptions;
    private boolean cityRotation;
    private int rotateCityFreq;
    private String startAt;
    private String stopAt;

    private Proxy() {}

    public long id() {
        return id;
    }

    /** @return may be {@code null} */
    public String login() {
        return login;
    }

    /** @return may be {@code null} */
    public String password() {
        return password;
    }

    /** @return {@code http} or {@code socks5} */
    public String protocol() {
        return protocol;
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public String geoCountry() {
        return geoCountry;
    }

    /** @return may be {@code null} */
    public String geoCity() {
        return geoCity;
    }

    /** @return may be {@code null} */
    public String geoOperator() {
        return geoOperator;
    }

    /** @return {@code true} — a private proxy, {@code false} — shared */
    public boolean isPrivate() {
        return isPrivate;
    }

    /** @return {@code /rotate} URL with the proxy token; {@code null} when IP rotation on demand is not supported. Keep it secret. */
    public String rotateIpUrl() {
        return rotateIpUrl;
    }

    /** @return automatic IP rotation, minutes (0–60); 0 — off */
    public int rotateIpFreq() {
        return rotateIpFreq;
    }

    /** @return fixed intervals enforced by the provider; {@code null} when configurable via {@code rotate_ip_freq} or unsupported */
    public List<Integer> rotateIpFreqOptions() {
        return rotateIpFreqOptions == null ? null : Collections.unmodifiableList(rotateIpFreqOptions);
    }

    /** @return server rotation within the city is supported */
    public boolean cityRotation() {
        return cityRotation;
    }

    /** @return city rotation frequency, hours: 0, 2, 8, 12 or 24; 0 — off */
    public int rotateCityFreq() {
        return rotateCityFreq;
    }

    /** @return ISO-8601 UTC */
    public String startAt() {
        return startAt;
    }

    /** @return ISO-8601 UTC */
    public String stopAt() {
        return stopAt;
    }
}
