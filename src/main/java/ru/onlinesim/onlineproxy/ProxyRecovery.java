package ru.onlinesim.onlineproxy;

import java.util.Collections;
import java.util.Map;

/** A recovery of a non-working private proxy ({@code orders().recover}). */
public final class ProxyRecovery extends Model {
    private long id;
    private long orderId;
    private boolean replaceAllowed;
    private String state;
    private Boolean precheck;
    private String reboot;
    private Boolean postcheck;
    private String replace;
    private Map<String, Change> replaceChanges;
    private String status;
    private Long ticketId;
    private int availableIn;
    private String createdAt;
    private String updatedAt;

    private ProxyRecovery() {}

    public long id() {
        return id;
    }

    public long orderId() {
        return orderId;
    }

    public boolean replaceAllowed() {
        return replaceAllowed;
    }

    /** @return {@code new}, {@code precheck}, {@code reboot}, {@code postcheck} or {@code replace} */
    public String state() {
        return state;
    }

    /** @return may be {@code null} */
    public Boolean precheck() {
        return precheck;
    }

    /** @return {@code success}, {@code throttle}, {@code fail}; may be {@code null} */
    public String reboot() {
        return reboot;
    }

    /** @return may be {@code null} */
    public Boolean postcheck() {
        return postcheck;
    }

    /** @return {@code equipment}, {@code proxy}, {@code out_of_stock}; may be {@code null} */
    public String replace() {
        return replace;
    }

    /** @return {@code null} unless replaced; empty when nothing changed */
    public Map<String, Change> replaceChanges() {
        return replaceChanges == null ? null : Collections.unmodifiableMap(replaceChanges);
    }

    /** @return {@code success}, {@code fail}, {@code expired}; {@code null} while in progress */
    public String status() {
        return status;
    }

    /** @return may be {@code null} */
    public Long ticketId() {
        return ticketId;
    }

    /** @return seconds until the next recovery is allowed */
    public int availableIn() {
        return availableIn;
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
