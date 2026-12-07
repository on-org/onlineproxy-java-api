package ru.onlinesim.onlineproxy;

import java.util.Map;

/** A protocol change of an order ({@code orders().changeProtocol}). */
public final class ProtocolChange extends Model {
    private long id;
    private long orderId;
    private Map<String, Change> changes;
    private String createdAt;
    private String updatedAt;

    private ProtocolChange() {}

    public long id() {
        return id;
    }

    public long orderId() {
        return orderId;
    }

    /** @return changed attributes ({@code protocol}, {@code login}, {@code password}, {@code host}, {@code port}, {@code proxy_id}); unchanged ones are absent */
    public Map<String, Change> changes() {
        return Json.map(changes);
    }

    public String createdAt() {
        return createdAt;
    }

    public String updatedAt() {
        return updatedAt;
    }
}
