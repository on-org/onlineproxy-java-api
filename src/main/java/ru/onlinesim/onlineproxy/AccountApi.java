package ru.onlinesim.onlineproxy;

import java.util.List;

/** Balances and configuration ({@code v1/user}, {@code v1/config}): {@code client.account()}. */
public final class AccountApi {
    private final Requester request;

    AccountApi(Requester request) {
        this.request = request;
    }

    /** @return money and bonus balances; the money amounts are JSON numbers here */
    public Balances payment() {
        return Json.convert(Requester.data(request.get("v1/user/payment")), Balances.class);
    }

    /**
     * Whether the balances cover {@code count} proxies at {@code price} each, and how the payment would be split.
     *
     * @param price USD decimal string
     * @param count 1–10
     * @return the check
     */
    public BalanceCheck checkBalance(String price, int count) {
        return Json.convert(
                Requester.data(
                        request.get("v1/user/payment/check-balance", Requester.query("price", price, "count", count))),
                BalanceCheck.class);
    }

    /** @return rental periods, days (deprecated by the server; prefer {@code sale().pools}) */
    public List<Integer> periods() {
        return Json.list(Json.convert(Requester.data(request.get("v1/config/periods")), Json.listOf(Integer.class)));
    }

    /** @return the service fee included in catalog prices */
    public Fee fee() {
        return Json.convert(Requester.data(request.get("v1/config/fee")), Fee.class);
    }
}
