package com.hutka.backend.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

/** POST /bookings/:id/start (23.3). Раздел 6.2: без фото «до» поездку начать нельзя. */
public record StartTripRequest(
        @NotEmpty(message = "Без фото «до» нельзя начать поездку")
        @Size(max = 20, message = "Добавьте не более 20 фотографий")
        List<@NotBlank(message = "Укажите ссылку на фото") @Size(max = 1024, message = "Ссылка на фото слишком длинная") String> photosBefore,
        @NotNull(message = "Укажите пробег") @PositiveOrZero(message = "Пробег не может быть отрицательным") Integer odometerKm,
        @NotNull(message = "Укажите уровень топлива или заряда")
        @PositiveOrZero(message = "Укажите уровень от 0 до 100%") @Max(value = 100, message = "Укажите уровень от 0 до 100%") Integer fuelOrChargePercent,
        @Size(max = 1000, message = "Описание повреждений не длиннее 1000 символов") String existingDamage
) {}
