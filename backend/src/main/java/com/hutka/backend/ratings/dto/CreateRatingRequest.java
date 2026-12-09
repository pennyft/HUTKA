package com.hutka.backend.ratings.dto;

import com.hutka.backend.ratings.enums.RatingTarget;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * POST /ratings (23.9). target = user — оценить вторую сторону поездки; target = car — оценить машину (только арендатор).
 * Арендатор оставляет две оценки по одной поездке (партнёру и машине), партнёр — одну (арендатору).
 */
public record CreateRatingRequest(
        @NotNull(message = "Укажите бронирование") UUID bookingId,
        @NotNull(message = "Выберите, кого или что оценить") RatingTarget target,
        @NotNull(message = "Поставьте оценку") @Min(value = 1, message = "Оценка должна быть от 1 до 5")
        @Max(value = 5, message = "Оценка должна быть от 1 до 5") Integer score,
        @Size(max = 1000, message = "Комментарий не длиннее 1000 символов") String comment
) {}
