package com.hutka.backend.booking.service;

import com.hutka.backend.booking.dto.FinishTripRequest;
import com.hutka.backend.booking.dto.StartTripRequest;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InspectionRequestValidationTest {

    private static final List<String> PHOTOS = List.of("https://example.com/car.jpg");

    @Test
    void bothActionsAcceptZeroAndFullPercent() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertThat(validator.validate(new StartTripRequest(PHOTOS, 0, 0, null))).isEmpty();
            assertThat(validator.validate(new FinishTripRequest(PHOTOS, "Минск, пр. Независимости, 1", 42, 100))).isEmpty();
        }
    }

    @Test
    void pickupRequiresValidReadingsAndLimitsDamageNotes() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            var request = new StartTripRequest(PHOTOS, -1, 101, "а".repeat(1001));
            assertThat(factory.getValidator().validate(request))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("odometerKm", "fuelOrChargePercent", "existingDamage");
        }
    }

    @Test
    void returningStillRequiresAddressAndPhotoAlongWithReadings() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            var request = new FinishTripRequest(List.of(), " ", null, null);
            assertThat(factory.getValidator().validate(request))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("photosAfter", "returnAddress", "odometerKm", "fuelOrChargePercent");
        }
    }
}
