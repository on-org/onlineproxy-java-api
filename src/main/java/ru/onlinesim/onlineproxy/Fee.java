package ru.onlinesim.onlineproxy;

import java.math.BigDecimal;

/** Service fee included in catalog prices ({@code account().fee()}). */
public final class Fee extends Model {
    private BigDecimal percent;
    private String min;

    private Fee() {}

    /** @return percent of the buyer price (a JSON number) */
    public BigDecimal percent() {
        return percent;
    }

    /** @return minimum fee and minimum price of one proxy, USD decimal string */
    public String min() {
        return min;
    }
}
