package ru.onlinesim.onlineproxy;

import java.math.BigDecimal;

/** Money and bonus balances ({@code account().payment()}). */
public final class Balances extends Model {
    private Payment payment;
    private Bonus bonus;

    private Balances() {}

    /** @return {@code null} if the user has no balance record */
    public Payment payment() {
        return payment;
    }

    /** @return {@code null} until the first bonus */
    public Bonus bonus() {
        return bonus;
    }

    /** Money balance record. Amounts are JSON numbers here (the API's exception), read as {@link BigDecimal}. */
    public static final class Payment extends Model {
        private long id;
        private long idUser;
        private BigDecimal spent;
        private BigDecimal incomeUsd;
        private BigDecimal incomeNow;
        private String createdAt;
        private String updatedAt;
        private BigDecimal balance;

        private Payment() {}

        public long id() {
            return id;
        }

        public long idUser() {
            return idUser;
        }

        public BigDecimal spent() {
            return spent;
        }

        public BigDecimal incomeUsd() {
            return incomeUsd;
        }

        public BigDecimal incomeNow() {
            return incomeNow;
        }

        /** @return may be {@code null} */
        public String createdAt() {
            return createdAt;
        }

        /** @return may be {@code null} */
        public String updatedAt() {
            return updatedAt;
        }

        public BigDecimal balance() {
            return balance;
        }
    }

    /** Bonus balance. */
    public static final class Bonus extends Model {
        private long id;
        private long userId;
        private String balance;
        private String createdAt;
        private String updatedAt;

        private Bonus() {}

        public long id() {
            return id;
        }

        public long userId() {
            return userId;
        }

        /** @return USD decimal string */
        public String balance() {
            return balance;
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
}
