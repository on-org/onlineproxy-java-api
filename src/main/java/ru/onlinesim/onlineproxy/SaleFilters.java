package ru.onlinesim.onlineproxy;

import java.util.List;

/** Filters as the server stores them: every key present, empty list = any. */
public final class SaleFilters extends Model {
    private List<String> geoCountry;
    private List<String> geoRegion;
    private List<String> geoCity;
    private List<String> geoOperator;
    private List<String> type;
    private List<String> protocol;
    private boolean cityRotation;

    private SaleFilters() {}

    public List<String> geoCountry() {
        return Json.list(geoCountry);
    }

    public List<String> geoRegion() {
        return Json.list(geoRegion);
    }

    public List<String> geoCity() {
        return Json.list(geoCity);
    }

    public List<String> geoOperator() {
        return Json.list(geoOperator);
    }

    public List<String> type() {
        return Json.list(type);
    }

    public List<String> protocol() {
        return Json.list(protocol);
    }

    public boolean cityRotation() {
        return cityRotation;
    }
}
