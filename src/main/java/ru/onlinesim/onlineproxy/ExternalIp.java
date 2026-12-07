package ru.onlinesim.onlineproxy;

/** The IP address seen through the proxy. */
public final class ExternalIp extends Model {
    private String ip;

    private ExternalIp() {}

    /** @return IPv4 or IPv6 */
    public String ip() {
        return ip;
    }
}
