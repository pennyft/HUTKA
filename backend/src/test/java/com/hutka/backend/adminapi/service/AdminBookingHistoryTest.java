package com.hutka.backend.adminapi.service;

import com.hutka.backend.adminapi.dto.AdminBookingDetailResponse.TimelineEvent;
import com.hutka.backend.booking.Booking;
import com.hutka.backend.payments.Payment;
import com.hutka.backend.payments.enums.PaymentKind;
import com.hutka.backend.payments.enums.PaymentStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AdminBookingHistoryTest {
    @Test
    void mergesRecordedActionsWithExistingTimestampsAndPaymentOutcome() {
        Instant created = Instant.parse("2026-12-10T09:00:00Z");
        UUID renter = UUID.randomUUID();
        UUID partner = UUID.randomUUID();
        Instant finished = created.plusSeconds(3600);
        Booking booking = Booking.builder().renterId(renter).createdAt(created)
                .confirmedAt(created.plusSeconds(60)).actualStartAt(created.plusSeconds(120))
                .actualEndAt(finished).build();
        booking.recordHistory("confirmed", booking.getConfirmedAt(), "partner", partner, null, null);
        booking.recordHistory("trip_extended", created.plusSeconds(180), "renter", renter, null,
                created.plusSeconds(5400));
        booking.recordHistory("trip_finished", finished, "renter", renter, "Минск, ул. Ленина, 1", null);

        var payment = Payment.builder().kind(PaymentKind.trip_charge).status(PaymentStatus.succeeded)
                .amount(new BigDecimal("12.50")).currency("BYN")
                .createdAt(finished.plusSeconds(1)).updatedAt(finished.plusSeconds(2)).build();

        var events = AdminBookingService.timeline(booking, null, List.of(payment), null);

        assertThat(events).extracting(TimelineEvent::event).containsExactly("created", "confirmed",
                "trip_started", "trip_extended", "trip_finished", "payment_trip_charge_created",
                "payment_trip_charge_succeeded");
        assertThat(events.get(1).actorId()).isEqualTo(partner);
        assertThat(events.get(3).newEndAt()).isEqualTo(created.plusSeconds(5400));
        assertThat(events.get(4).detail()).isEqualTo("Минск, ул. Ленина, 1");
        assertThat(events.get(6).detail()).isEqualTo("12.50 BYN");
    }
}
