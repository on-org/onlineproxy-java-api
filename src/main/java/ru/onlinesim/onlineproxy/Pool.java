package ru.onlinesim.onlineproxy;

/** A sale pool: one period, country, type and price, with the stock at that price ({@code sale().pools}). */
public final class Pool extends Model {
    private Filters filters;
    private int count;
    private String price;
    private int period;

    private Pool() {}

    public Filters filters() {
        return filters;
    }

    /** @return proxies available at this price */
    public int count() {
        return count;
    }

    /** @return USD decimal string: pass it unchanged to {@code sale().orderMany} / {@code batchOrder} */
    public String price() {
        return price;
    }

    /** @return days */
    public int period() {
        return period;
    }

    /** Country and type of a pool. */
    public static final class Filters extends Model {
        private String geoCountry;
        private String type;

        private Filters() {}

        public String geoCountry() {
            return geoCountry;
        }

        public String type() {
            return type;
        }
    }
}
