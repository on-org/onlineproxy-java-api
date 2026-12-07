package ru.onlinesim.onlineproxy;

/** Account balance ({@code client().balance()}). */
public final class Balance extends Model {
    private String balance;

    private Balance() {}

    /** @return balance, USD decimal string ({@code "97.50"}); negative when below zero */
    public String balance() {
        return balance;
    }
}
