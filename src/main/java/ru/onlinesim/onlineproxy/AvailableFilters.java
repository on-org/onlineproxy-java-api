package ru.onlinesim.onlineproxy;

import java.util.List;

/** Filter values of proxies available for purchase ({@code client().filters()}). The server may send a list as an object with numeric keys; the client normalizes every list to a {@link java.util.List}, in order. */
public final class AvailableFilters extends Model {
    private List<String> geoCountry;
    private List<String> geoRegion;
    private List<City> geoCity;
    private List<Operator> geoOperator;
    private List<String> type;
    private List<String> protocol;

    private AvailableFilters() {}

    /** @return countries; may contain {@code null} (a device without a country) */
    public List<String> geoCountry() {
        return Json.list(geoCountry);
    }

    /** @return regions; may contain {@code null} */
    public List<String> geoRegion() {
        return Json.list(geoRegion);
    }

    /** @return cities with their country */
    public List<City> geoCity() {
        return Json.list(geoCity);
    }

    /** @return operators with their country */
    public List<Operator> geoOperator() {
        return Json.list(geoOperator);
    }

    /** @return {@code private} / {@code shared} */
    public List<String> type() {
        return Json.list(type);
    }

    /** @return {@code http} / {@code socks5} */
    public List<String> protocol() {
        return Json.list(protocol);
    }

    /** A city with its country. */
    public static final class City extends Model {
        private String geoCity;
        private String geoCountry;

        private City() {}

        public String geoCity() {
            return geoCity;
        }

        public String geoCountry() {
            return geoCountry;
        }
    }

    /** An operator with its country. */
    public static final class Operator extends Model {
        private String geoOperator;
        private String geoCountry;

        private Operator() {}

        public String geoOperator() {
            return geoOperator;
        }

        public String geoCountry() {
            return geoCountry;
        }
    }
}
