package ru.onlinesim.onlineproxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static ru.onlinesim.onlineproxy.Fake.fixture;
import static ru.onlinesim.onlineproxy.Fake.parse;
import static ru.onlinesim.onlineproxy.Fake.path;
import static ru.onlinesim.onlineproxy.Fake.query;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** {@code client.account()} through a fake transport with the captures as answers. */
class AccountTest {
    @Test
    void paymentGetsV1UserPaymentAmountsAreNumbersBonusMayBeNull() {
        String json = fixture("get_api_v1_user_payment_200");
        Fake f = Fake.client().json(json);
        Balances balances = f.client.account().payment();
        assertEquals(parse(json).getAsJsonObject().get("data"), parse(balances.toString()));
        assertEquals(new BigDecimal("97.5"), balances.payment().balance());
        assertEquals(new BigDecimal("2.5"), balances.payment().spent());
        assertNull(balances.bonus());
        assertEquals("v1/user/payment", path(f.last()));
    }

    @Test
    void checkBalanceGetsV1UserPaymentCheckBalance() {
        Fake f = Fake.client()
                .json(fixture("get_api_v1_user_payment_check-balance_200"))
                .reply(422, fixture("get_api_v1_user_payment_check-balance_422"));
        BalanceCheck check = f.client.account().checkBalance("1.00", 1);
        assertEquals(
                parse(fixture("get_api_v1_user_payment_check-balance_200"))
                        .getAsJsonObject()
                        .get("data"),
                parse(check.toString()));
        assertTrue(check.enough());
        assertEquals("0.00", check.lack());
        assertEquals("96.50", check.balanceLeft());
        assertEquals("v1/user/payment/check-balance", path(f.call(0)));
        assertEquals(List.of("price=1.00", "count=1"), query(f.call(0)));
        ValidationException e =
                assertThrows(ValidationException.class, () -> f.client.account().checkBalance("", 0));
        assertEquals(List.of("The count field is required."), e.getErrors().get("count"));
    }

    @Test
    void periodsGetsV1ConfigPeriodsUnwrapped() {
        Fake f = Fake.client().json(fixture("get_api_v1_config_periods_200"));
        assertEquals(List.of(1, 7, 14), f.client.account().periods());
        assertEquals("v1/config/periods", path(f.last()));
    }

    @Test
    void feeGetsV1ConfigFeePercentANumberMinAString() {
        Fake f = Fake.client().json(fixture("get_api_v1_config_fee_200"));
        Fee fee = f.client.account().fee();
        assertEquals(new BigDecimal("30"), fee.percent());
        assertEquals("0.30", fee.min());
        assertEquals("v1/config/fee", path(f.last()));
    }
}
