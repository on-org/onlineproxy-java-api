package ru.onlinesim.onlineproxy;

import java.util.Collections;
import java.util.List;

/** What purchases of a pool would get ({@code sale().offer}). */
public final class Offer extends Model {
    private List<String> geoCity;
    private List<String> geoOperator;
    private Rotate rotate;
    private List<String> network;
    private boolean vpn;
    private boolean fingerprintSupported;

    private Offer() {}

    public List<String> geoCity() {
        return Json.list(geoCity);
    }

    public List<String> geoOperator() {
        return Json.list(geoOperator);
    }

    /** @return {@code null} when unknown */
    public Rotate rotate() {
        return rotate;
    }

    /** @return {@code 3g}, {@code 4g}, {@code 5g} */
    public List<String> network() {
        return Json.list(network);
    }

    public boolean vpn() {
        return vpn;
    }

    public boolean fingerprintSupported() {
        return fingerprintSupported;
    }

    /** IP rotation of an offer. */
    public static final class Rotate extends Model {
        private boolean configurable;
        private List<Integer> freq;

        private Rotate() {}

        public boolean configurable() {
            return configurable;
        }

        /** @return fixed intervals, minutes; {@code null} when configurable */
        public List<Integer> freq() {
            return freq == null ? null : Collections.unmodifiableList(freq);
        }
    }
}
