package com.hutka.backend.payments;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RefundSplitTest {

    @Test
    void fullRefundReversesTheWholeChargeIncludingCommission() {
        assertEquals(new PaymentRules.Split(money("-100.00"), money("-20.00"), money("-80.00")),
                PaymentRules.refundSplit(money("100.00"), money("100.00"), money("20.00")));
    }

    @Test
    void partialRefundUsesTheOriginalEffectiveCommissionAndBalancesToTheCent() {
        assertEquals(new PaymentRules.Split(money("-25.27"), money("-3.37"), money("-21.90")),
                PaymentRules.refundSplit(money("25.27"), money("90.00"), money("12.00")));
    }

    @Test
    void overRefundIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> PaymentRules.refundSplit(money("100.01"), money("100.00"), money("20.00")));
    }

    @Test
    void subCentRefundIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> PaymentRules.refundSplit(money("0.001"), money("100.00"), money("20.00")));
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
