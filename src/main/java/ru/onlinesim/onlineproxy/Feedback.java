package ru.onlinesim.onlineproxy;

/** Feedback on an order. */
public final class Feedback extends Model {
    private long id;
    private long orderId;
    private Boolean rating;
    private String review;
    private String createdAt;
    private String updatedAt;

    private Feedback() {}

    public long id() {
        return id;
    }

    public long orderId() {
        return orderId;
    }

    /** @return {@code true} — good, {@code false} — bad; may be {@code null} */
    public Boolean rating() {
        return rating;
    }

    /** @return may be {@code null} */
    public String review() {
        return review;
    }

    public String createdAt() {
        return createdAt;
    }

    public String updatedAt() {
        return updatedAt;
    }
}
