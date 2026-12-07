package ru.onlinesim.onlineproxy;

/** Base class of every exception thrown by the SDK. Unchecked. */
public class OnlineProxyException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    /** @param message the detail message */
    public OnlineProxyException(String message) {
        super(message);
    }

    /**
     * @param message the detail message
     * @param cause   the cause
     */
    public OnlineProxyException(String message, Throwable cause) {
        super(message, cause);
    }
}
