package ru.onlinesim.onlineproxy;

/** Current connection settings of an order. */
public final class Credentials extends Model {
    private String protocol;
    private String host;
    private int port;
    private String login;
    private String password;

    private Credentials() {}

    public String protocol() {
        return protocol;
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public String login() {
        return login;
    }

    public String password() {
        return password;
    }
}
