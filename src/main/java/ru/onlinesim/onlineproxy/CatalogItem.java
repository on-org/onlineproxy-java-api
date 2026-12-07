package ru.onlinesim.onlineproxy;

import java.util.List;

/** Public price overview of a country ({@code sale().catalog()}). */
public final class CatalogItem extends Model {
    private String country;
    private List<TypePrice> types;
    private List<Period> periods;

    private CatalogItem() {}

    /** @return ISO 3166-1 alpha-2 */
    public String country() {
        return country;
    }

    /** @return {@code shared}, then {@code private}: minimum over all periods */
    public List<TypePrice> types() {
        return Json.list(types);
    }

    /** @return periods 1, 7, 30 in this order */
    public List<Period> periods() {
        return Json.list(periods);
    }

    /** Price of a proxy type. */
    public static final class TypePrice extends Model {
        private String type;
        private String price;

        private TypePrice() {}

        /** @return {@code shared} or {@code private} */
        public String type() {
            return type;
        }

        /** @return minimum price, USD decimal string; {@code null} — not in stock */
        public String price() {
            return price;
        }
    }

    /** Prices of one period. */
    public static final class Period extends Model {
        private int period;
        private List<TypePrice> types;

        private Period() {}

        /** @return days */
        public int period() {
            return period;
        }

        /** @return {@code shared}, then {@code private} */
        public List<TypePrice> types() {
            return Json.list(types);
        }
    }
}
