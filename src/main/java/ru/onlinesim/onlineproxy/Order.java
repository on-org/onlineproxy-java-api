package ru.onlinesim.onlineproxy;

import com.google.gson.annotations.SerializedName;

/** An order ({@code OrderResource}). */
public class Order extends Model {
    private long id;
    private long proxyId;
    private long userId;
    private String login;
    private String password;
    private String protocol;
    private String host;
    private int port;
    private String ipVersion;

    @SerializedName("private")
    private boolean isPrivate;

    private String geoCountry;
    private String geoRegion;
    private String geoCity;
    private String geoOperator;
    private String rotateIpToken;
    private int rotateIpFreq;
    private String ipRotatedAt;
    private boolean cityRotation;
    private int rotateCityFreq;
    private String cityRotatedAt;
    private String credentialsChangedAt;
    private String credentialsChangeSeenAt;
    private String fingerprint;
    private String price;
    private String fee;
    private String income;
    private String bonus;
    private Integer prolongPeriod;
    private String prolongStatus;
    private Long prolongOrderId;
    private int period;
    private Long batchOrderId;
    private String stopAt;
    private String createdAt;
    private String updatedAt;

    Order() {}

    public long id() {
        return id;
    }

    public long proxyId() {
        return proxyId;
    }

    public long userId() {
        return userId;
    }

    public String login() {
        return login;
    }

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

    /** @return {@code IPv4} or {@code IPv6} */
    public String ipVersion() {
        return ipVersion;
    }

    /** @return {@code true} — private, {@code false} — shared */
    public boolean isPrivate() {
        return isPrivate;
    }

    public String geoCountry() {
        return geoCountry;
    }

    /** @return may be {@code null} */
    public String geoRegion() {
        return geoRegion;
    }

    /** @return may be {@code null} */
    public String geoCity() {
        return geoCity;
    }

    /** @return may be {@code null} */
    public String geoOperator() {
        return geoOperator;
    }

    /** @return {@code null} unless the order supports configurable IP rotation */
    public String rotateIpToken() {
        return rotateIpToken;
    }

    /** @return minutes; 0 — off */
    public int rotateIpFreq() {
        return rotateIpFreq;
    }

    /** @return may be {@code null} */
    public String ipRotatedAt() {
        return ipRotatedAt;
    }

    public boolean cityRotation() {
        return cityRotation;
    }

    /** @return hours; 0 — off */
    public int rotateCityFreq() {
        return rotateCityFreq;
    }

    /** @return may be {@code null} */
    public String cityRotatedAt() {
        return cityRotatedAt;
    }

    /** @return may be {@code null} */
    public String credentialsChangedAt() {
        return credentialsChangedAt;
    }

    /** @return may be {@code null} */
    public String credentialsChangeSeenAt() {
        return credentialsChangeSeenAt;
    }

    /** @return may be {@code null} */
    public String fingerprint() {
        return fingerprint;
    }

    /** @return USD decimal string */
    public String price() {
        return price;
    }

    /** @return USD decimal string */
    public String fee() {
        return fee;
    }

    /** @return USD decimal string */
    public String income() {
        return income;
    }

    /** @return USD decimal string; may be {@code null} */
    public String bonus() {
        return bonus;
    }

    /** @return auto-renewal period, days; {@code null} — off */
    public Integer prolongPeriod() {
        return prolongPeriod;
    }

    /** @return {@code success}, {@code low_balance}, {@code missing}, {@code out_of_stock}, {@code failed}; may be {@code null} */
    public String prolongStatus() {
        return prolongStatus;
    }

    /** @return may be {@code null} */
    public Long prolongOrderId() {
        return prolongOrderId;
    }

    /** @return days */
    public int period() {
        return period;
    }

    /** @return may be {@code null} */
    public Long batchOrderId() {
        return batchOrderId;
    }

    public String stopAt() {
        return stopAt;
    }

    /** @return may be {@code null} */
    public String createdAt() {
        return createdAt;
    }

    /** @return may be {@code null} */
    public String updatedAt() {
        return updatedAt;
    }
}
