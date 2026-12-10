package com.hutka.backend.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

/** POST /bookings/:id/finish (23.3). Раздел 6.2: без фото «после» завершить поездку нельзя. */
public record FinishTripRequest(
        @NotEmpty(message = "Без фото «после» нельзя завершить поездку")
        @Size(max = 20, message = "Добавьте не более 20 фотографий")
        List<@NotBlank(message = "Укажите ссылку на фото") @Size(max = 1024, message = "Ссылка на фото слишком длинная") String> photosAfter,
        @NotBlank(message = "Укажите адрес стоянки")
        @Size(max = 255, message = "Адрес стоянки не длиннее 255 символов") String returnAddress,
        @NotNull(message = "Укажите пробег") @PositiveOrZero(message = "Пробег не может быть отрицательным") Integer odometerKm,
        @NotNull(message = "Укажите уровень топлива или заряда")
        @PositiveOrZero(message = "Укажите уровень от 0 до 100%") @Max(value = 100, message = "Укажите уровень от 0 до 100%") Integer fuelOrChargePercent
) {}
