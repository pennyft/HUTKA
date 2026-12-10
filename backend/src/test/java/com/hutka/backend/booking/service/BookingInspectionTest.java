package com.hutka.backend.booking.service;

import com.hutka.backend.booking.Booking;
import com.hutka.backend.booking.BookingRepository;
import com.hutka.backend.booking.dto.BookingResponse.Inspection;
import com.hutka.backend.booking.dto.FinishTripRequest;
import com.hutka.backend.booking.dto.StartTripRequest;
import com.hutka.backend.car.Car;
import com.hutka.backend.car.CarRepository;
import com.hutka.backend.car.enums.CarStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingInspectionTest {

    @Mock private BookingRepository bookings;
    @Mock private CarRepository cars;
    @Mock private BookingNotifier notifier;
    @Mock private PddDiscountPort discounts;
    @Mock private PhotoUrlPolicy photos;
    @Mock private ApplicationEventPublisher events;
    @Mock private TransactionTemplate transactions;
    @Spy private PricingService pricing = new PricingService();
    @InjectMocks private BookingService service;

    @Test
    void pickupAndReturnKeepSeparateReadingsThatBothPartiesCanRead() {
        UUID renter = UUID.randomUUID();
        UUID partner = UUID.randomUUID();
        Instant now = Instant.now();
        String address = "Минск, пр. Независимости, 1";
        List<String> before = List.of("https://example.com/before.jpg");
        List<String> after = List.of("https://example.com/after.jpg");
        Car car = Car.builder().id(UUID.randomUUID()).partnerId(partner).status(CarStatus.reserved)
                .address(address).latitude(BigDecimal.valueOf(53.9)).longitude(BigDecimal.valueOf(27.5)).build();
        Booking booking = Booking.builder().id(UUID.randomUUID()).renterId(renter).carId(car.getId())
                .plannedStartAt(now.minusSeconds(10)).plannedEndAt(now.plusSeconds(3600))
                .confirmedAt(now.minusSeconds(20)).pricePerHour(BigDecimal.TEN).build();
        when(bookings.findById(booking.getId())).thenReturn(Optional.of(booking));
        when(bookings.findByIdForUpdate(booking.getId())).thenReturn(Optional.of(booking));
        when(cars.findById(car.getId())).thenReturn(Optional.of(car));
        when(cars.findByIdForUpdate(car.getId())).thenReturn(Optional.of(car));
        when(transactions.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(mock(TransactionStatus.class));
        });

        assertThat(service.findById(partner, booking.getId()).pickupInspection()).isNull();
        var pickup = service.start(renter, booking.getId(), new StartTripRequest(before, 82750, 60, "  Царапина на бампере "));
        assertThat(pickup.pickupInspection()).isEqualTo(new Inspection(82750, 60, "Царапина на бампере"));
        assertThat(pickup.returnInspection()).isNull();

        var result = service.finish(renter, booking.getId(), new FinishTripRequest(after, address, 82800, 0));
        assertThat(result.returnInspection()).isEqualTo(new Inspection(82800, 0, null));
        assertThat(result.pickupInspection()).isEqualTo(pickup.pickupInspection());
        assertThat(result.returnAddress()).isEqualTo(address);
        assertThat(result.photosBefore()).isEqualTo(before);
        assertThat(result.photosAfter()).isEqualTo(after);
        assertThat(service.findById(renter, booking.getId())).isEqualTo(result);
        assertThat(service.findById(partner, booking.getId())).isEqualTo(result);
        assertThatThrownBy(() -> service.findById(UUID.randomUUID(), booking.getId()))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
    }
}
