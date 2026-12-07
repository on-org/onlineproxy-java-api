package ru.onlinesim.onlineproxy;

/** A purchase saved to run after a balance top-up ({@code sale().createDeferredOrder}). */
public final class DeferredOrder extends Model {
    private long id;
    private long userId;
    private Long paymentOrderId;
    private Long shopUserId;
    private Long proxyId;
    private SaleFilters filters;
    private int period;
    private String price;
    private boolean testAllowReal;
    private String status;
    private Long orderId;
    private String createdAt;
    private String updatedAt;

    private DeferredOrder() {}

    public long id() {
        return id;
    }

    public long userId() {
        return userId;
    }

    /** @return may be {@code null} */
    public Long paymentOrderId() {
        return paymentOrderId;
    }

    /** @return may be {@code null} */
    public Long shopUserId() {
        return shopUserId;
    }

    /** @return may be {@code null} */
    public Long proxyId() {
        return proxyId;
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

    /** @return backend test flag; always {@code false} for real orders */
    public boolean testAllowReal() {
        return testAllowReal;
    }

    /** @return {@code new}, {@code pending}, {@code success}, {@code missing}, {@code low_balance}, {@code failed} or {@code expired} */
    public String status() {
        return status;
    }

    /** @return the order bought, once done; may be {@code null} */
    public Long orderId() {
        return orderId;
    }

    public String createdAt() {
        return createdAt;
    }

    public String updatedAt() {
        return updatedAt;
    }
}
