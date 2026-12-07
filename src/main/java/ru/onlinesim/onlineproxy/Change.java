package ru.onlinesim.onlineproxy;

/** A changed attribute: apply {@code to}. Numbers (port, proxy id) come as their decimal string. */
public final class Change extends Model {
    private String from;
    private String to;

    private Change() {}

    /** @return old value */
    public String from() {
        return from;
    }

    /** @return new value */
    public String to() {
        return to;
    }
}
