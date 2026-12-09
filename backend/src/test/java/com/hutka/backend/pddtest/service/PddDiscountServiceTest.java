package com.hutka.backend.pddtest.service;

import com.hutka.backend.pddtest.PddDiscount;
import com.hutka.backend.pddtest.PddDiscountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PddDiscountServiceTest {
    private final UUID userId = UUID.randomUUID();
    private final UUID bookingId = UUID.randomUUID();
    private final Instant createdAt = Instant.parse("2026-10-20T10:00:00Z");
    private final Instant expiresAt = Instant.parse("2026-10-22T10:00:00Z");
    private final PddDiscountRepository discounts = mock(PddDiscountRepository.class);
    private final PddDiscountService service = new PddDiscountService(discounts);
    private final PddDiscount discount = PddDiscount.builder().expiresAt(expiresAt).build();

    @Test
    void reservesOnCreationAndConsumesTheReservationEvenAfterExpiry() {
        when(discounts.findValidForUpdate(userId, createdAt, PageRequest.of(0, 1))).thenReturn(List.of(discount));
        when(discounts.findByBookingIdForUpdate(bookingId)).thenReturn(Optional.of(discount));

        assertThat(service.reserveDiscount(userId, bookingId, createdAt)).isTrue();
        assertThat(discount.getBookingId()).isEqualTo(bookingId);
        assertThat(discount.getUsedAt()).isNull();

        assertThat(service.consumeDiscount(UUID.randomUUID(), expiresAt)).isFalse();
        assertThat(service.consumeDiscount(bookingId, expiresAt)).isTrue();
        assertThat(discount.getUsedAt()).isEqualTo(expiresAt);
    }

    @Test
    void cancellationReleasesTheReservationWithoutExtendingItsExpiry() {
        discount.setBookingId(bookingId);
        when(discounts.findByBookingIdForUpdate(bookingId)).thenReturn(Optional.of(discount));

        service.releaseDiscount(bookingId);

        assertThat(discount.getBookingId()).isNull();
        assertThat(discount.getUsedAt()).isNull();
        assertThat(discount.getExpiresAt()).isEqualTo(expiresAt);
    }
}
