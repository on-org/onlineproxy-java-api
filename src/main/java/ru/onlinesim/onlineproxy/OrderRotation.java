package ru.onlinesim.onlineproxy;

/** Answer of {@code orders().rotate}. */
public final class OrderRotation extends Model {
    private int rotateIpAvailableIn;

    private OrderRotation() {}

    /** @return seconds until the next rotation is allowed */
    public int rotateIpAvailableIn() {
        return rotateIpAvailableIn;
    }
}
