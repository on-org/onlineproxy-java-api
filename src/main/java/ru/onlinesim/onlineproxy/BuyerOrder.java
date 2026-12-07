package ru.onlinesim.onlineproxy;

import java.math.BigDecimal;

/** An order of {@code orders().list()}: {@link Order} plus loaded relations. */
public final class BuyerOrder extends Order {
    private ProxyRef proxy;
    private Cashback cashback;
    private BonusTransaction debitBonusTransaction;
    private BonusTransaction creditBonusTransaction;

    private BuyerOrder() {}

    public ProxyRef proxy() {
        return proxy;
    }

    /** @return may be {@code null} */
    public Cashback cashback() {
        return cashback;
    }

    /** @return may be {@code null} */
    public BonusTransaction debitBonusTransaction() {
        return debitBonusTransaction;
    }

    /** @return may be {@code null} */
    public BonusTransaction creditBonusTransaction() {
        return creditBonusTransaction;
    }

    /** The proxy of an order. */
    public static final class ProxyRef extends Model {
        private long id;
        private String hostname;

        private ProxyRef() {}

        public long id() {
            return id;
        }

        /** @return may be {@code null} */
        public String hostname() {
            return hostname;
        }
    }

    /** Cashback of an order. */
    public static final class Cashback extends Model {
        private long id;
        private long orderId;
        private BigDecimal percent;
        private String refund;
        private String writeOff;
        private Long userId;
        private String createdAt;
        private String updatedAt;

        private Cashback() {}

        public long id() {
            return id;
        }

        public long orderId() {
            return orderId;
        }

        /** @return may be {@code null} */
        public BigDecimal percent() {
            return percent;
        }

        /** @return USD decimal string */
        public String refund() {
            return refund;
        }

        /** @return USD decimal string */
        public String writeOff() {
            return writeOff;
        }

        /** @return may be {@code null} */
        public Long userId() {
            return userId;
        }

        /** @return may be {@code null} */
        public String createdAt() {
            return createdAt;
        }

        /** @return may be {@code null} */
        public String updatedAt() {
            return updatedAt;
        }
    }

    /** A bonus balance transaction of an order. */
    public static final class BonusTransaction extends Model {
        private long id;
        private long bonusId;
        private String type;
        private String kind;
        private String amount;
        private String before;
        private String after;
        private long orderId;
        private String createdAt;

        private BonusTransaction() {}

        public long id() {
            return id;
        }

        public long bonusId() {
            return bonusId;
        }

        /** @return {@code credit} or {@code debit} */
        public String type() {
            return type;
        }

        /** @return {@code order} */
        public String kind() {
            return kind;
        }

        public String amount() {
            return amount;
        }

        public String before() {
            return before;
        }

        public String after() {
            return after;
        }

        public long orderId() {
            return orderId;
        }

        /** @return {@code Y-m-d H:i:s} in UTC+3, not ISO-8601 */
        public String createdAt() {
            return createdAt;
        }
    }
}
