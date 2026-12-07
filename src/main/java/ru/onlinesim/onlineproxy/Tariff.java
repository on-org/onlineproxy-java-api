package ru.onlinesim.onlineproxy;

/** A rental period with its current minimum price ({@code client().tariffs()}). */
public final class Tariff extends Model {
    private int period;
    private String price;

    private Tariff() {}

    /** @return days */
    public int period() {
        return period;
    }

    /** @return minimum price, USD decimal string: pass it unchanged to {@code client().order} */
    public String price() {
        return price;
    }
}
