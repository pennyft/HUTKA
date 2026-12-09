package com.hutka.backend.adminapi.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;

import java.math.BigDecimal;

/** PATCH: меняются только переданные поля. Границы — из смысла параметров (раздел 7.1, 16.9); в ТЗ они не заданы. */
public record UpdateSettingsRequest(
        @DecimalMin(value = "0.00", message = "Комиссия должна быть от 0 до 100%")
        @DecimalMax(value = "100.00", message = "Комиссия должна быть от 0 до 100%")
        @Digits(integer = 3, fraction = 2, message = "Укажите комиссию с точностью до двух знаков после запятой")
        BigDecimal commissionPercent,
        @DecimalMin(value = "1.00", message = "Порог рейтинга должен быть от 1 до 5")
        @DecimalMax(value = "5.00", message = "Порог рейтинга должен быть от 1 до 5")
        @Digits(integer = 1, fraction = 2, message = "Укажите порог рейтинга с точностью до двух знаков после запятой")
        BigDecimal minRatingThreshold,
        @Min(value = 1, message = "Минимальное количество оценок должно быть не меньше 1") Integer minRatingsCount) {}
