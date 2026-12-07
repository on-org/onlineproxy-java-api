package ru.onlinesim.onlineproxy;

/** An e-mail notification once matching proxies are in stock ({@code sale().subscribe}). */
public final class Subscription extends Model {
    private long id;
    private long userId;
    private String email;
    private SaleFilters filters;
    private Integer period;
    private String checkAt;
    private String satisfiedAt;
    private String createdAt;
    private String updatedAt;

    private Subscription() {}

    public long id() {
        return id;
    }

    public long userId() {
        return userId;
    }

    public String email() {
        return email;
    }

    public SaleFilters filters() {
        return filters;
    }

    /** @return days; {@code null} — any period */
    public Integer period() {
        return period;
    }

    /** @return may be {@code null} */
    public String checkAt() {
        return checkAt;
    }

    /** @return may be {@code null} */
    public String satisfiedAt() {
        return satisfiedAt;
    }

    public String createdAt() {
        return createdAt;
    }

    public String updatedAt() {
        return updatedAt;
    }
}
