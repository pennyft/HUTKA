package com.hutka.backend.booking.service;

import com.hutka.backend.booking.BookingRepository;
import com.hutka.backend.car.Car;
import com.hutka.backend.car.enums.BookingMode;
import com.hutka.backend.car.enums.CarStatus;
import com.hutka.backend.car.enums.ModerationStatus;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class AvailabilityServiceTest {
    @Test
    void extensionUsesOnlyTheAddedIntervalAndRejectsAnOverlappingBooking() {
        var repository = mock(BookingRepository.class);
        var availability = new AvailabilityService(repository);
        var car = Car.builder().id(UUID.randomUUID()).status(CarStatus.in_trip).build();
        var from = Instant.parse("2026-12-10T09:00:00Z");
        var end = from.plusSeconds(1800);

        assertThatCode(() -> availability.assertCanExtend(car, from, end)).doesNotThrowAnyException();

        when(repository.existsOverlapping(eq(car.getId()), anySet(), eq(from), eq(end))).thenReturn(true);
        assertThatThrownBy(() -> availability.assertCanExtend(car, from, end))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
    }

    @Test
    void requiresPhotoForNewBookings() {
        var availability = new AvailabilityService(mock(BookingRepository.class));
        var car = Car.builder().moderationStatus(ModerationStatus.approved).bookingMode(BookingMode.instant).build();
        var now = Instant.parse("2026-12-10T09:00:00Z");
        var start = now.plusSeconds(300);
        var end = start.plusSeconds(3600);

        assertThatThrownBy(() -> availability.assertCanBook(car, start, end, now))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");

        car.setPhotos(List.of("https://example.com/car.jpg"));
        assertThatCode(() -> availability.assertCanBook(car, start, end, now)).doesNotThrowAnyException();
    }
}
