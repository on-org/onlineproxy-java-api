package ru.onlinesim.onlineproxy;

/** A queued purchase of several proxies ({@code sale().batchOrder}). */
public final class BatchOrder extends Model {
    private long id;
    private long userId;
    private SaleFilters filters;
    private int period;
    private String price;
    private int count;
    private String status;
    private String createdAt;
    private String updatedAt;

    private BatchOrder() {}

    public long id() {
        return id;
    }

    public long userId() {
        return userId;
    }

    public SaleFilters filters() {
        return filters;
    }

    /** @return days */
    public int period() {
        return period;
    }

    /** @return USD decimal string */
    public String price() {
        return price;
    }

    public int count() {
        return count;
    }

    /** @return {@code new} in the create response; later {@code in_progress}, {@code success}, {@code low_balance}, {@code out_of_stock}, {@code failed}, {@code expired}, {@code timeout} */
    public String status() {
        return status;
    }

    public String createdAt() {
        return createdAt;
    }

    public String updatedAt() {
        return updatedAt;
    }
}
