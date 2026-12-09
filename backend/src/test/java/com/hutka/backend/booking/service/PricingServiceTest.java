package com.hutka.backend.booking.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PricingServiceTest {

    private final PricingService pricing = new PricingService();

    @Test
    void chargesOnlyActualTimeWhenStartingAfterPlannedReturn() {
        var result = pricing.calculateFinal(Instant.parse("2026-12-09T10:30:00Z"),
                Instant.parse("2026-12-09T10:45:00Z"), Instant.parse("2026-12-09T10:15:00Z"),
                new BigDecimal("60.00"), false);

        assertThat(result.overdueHours()).isEqualByComparingTo("0.25");
        assertThat(result.finalPrice()).isEqualByComparingTo("22.50");
    }
}
