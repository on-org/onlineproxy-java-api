package ru.onlinesim.onlineproxy;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

/**
 * Changes of {@code orders().update}. Immutable: every setter returns a copy. Fields left unset keep their values.
 *
 * <pre>{@code
 * client.orders().update(id, OrderUpdate.create().rotateIpFreq(5).prolongPeriod(7));
 * client.orders().update(id, OrderUpdate.create().prolongPeriod(null)); // auto-renewal off
 * }</pre>
 */
public final class OrderUpdate {
    private final JsonObject body;

    private OrderUpdate(JsonObject body) {
        this.body = body;
    }

    /** @return no changes */
    public static OrderUpdate create() {
        return new OrderUpdate(new JsonObject());
    }

    /**
     * @param minutes automatic IP rotation, 0–60; 0 — off
     * @return a copy with the field set
     */
    public OrderUpdate rotateIpFreq(int minutes) {
        JsonObject copy = body.deepCopy();
        copy.addProperty("rotate_ip_freq", minutes);
        return new OrderUpdate(copy);
    }

    /**
     * @param hours city rotation: 0, 2, 8, 12 or 24; 0 — off
     * @return a copy with the field set
     */
    public OrderUpdate rotateCityFreq(int hours) {
        JsonObject copy = body.deepCopy();
        copy.addProperty("rotate_city_freq", hours);
        return new OrderUpdate(copy);
    }

    /**
     * @param days auto-renewal period (one of the order's periods); {@code null} turns auto-renewal off (sent as
     *             {@code null})
     * @return a copy with the field set
     */
    public OrderUpdate prolongPeriod(Integer days) {
        JsonObject copy = body.deepCopy();
        if (days == null) copy.add("prolong_period", JsonNull.INSTANCE);
        else copy.addProperty("prolong_period", days);
        return new OrderUpdate(copy);
    }

    JsonObject body() {
        return body.deepCopy();
    }

    @Override
    public String toString() {
        return "OrderUpdate" + body;
    }
}
