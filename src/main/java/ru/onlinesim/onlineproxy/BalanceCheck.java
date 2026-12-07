package ru.onlinesim.onlineproxy;

/** Whether the balances cover a purchase ({@code account().checkBalance}). */
public final class BalanceCheck extends Model {
    private boolean enough;
    private String lack;
    private String bonusUsage;
    private String bonusLeft;
    private String bonusCredit;
    private String balanceUsage;
    private String balanceLeft;

    private BalanceCheck() {}

    public boolean enough() {
        return enough;
    }

    public String lack() {
        return lack;
    }

    public String bonusUsage() {
        return bonusUsage;
    }

    public String bonusLeft() {
        return bonusLeft;
    }

    public String bonusCredit() {
        return bonusCredit;
    }

    public String balanceUsage() {
        return balanceUsage;
    }

    public String balanceLeft() {
        return balanceLeft;
    }
}
