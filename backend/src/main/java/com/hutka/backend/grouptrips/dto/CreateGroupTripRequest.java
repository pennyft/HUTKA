package com.hutka.backend.grouptrips.dto;

import com.hutka.backend.grouptrips.GroupTripRules;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** POST /group-trips (23.5, 8): маршрут, максимальное число участников (включая организатора), дата поездки (yyyy-MM-dd). */
public record CreateGroupTripRequest(
        @NotBlank(message = "Укажите маршрут") @Size(max = 300, message = "Маршрут не длиннее 300 символов") String route,
        @NotNull(message = "Укажите максимальное число участников")
        @Min(value = GroupTripRules.MIN_PARTICIPANTS, message = "Укажите от 2 до 50 участников, включая организатора")
        @Max(value = GroupTripRules.MAX_PARTICIPANTS, message = "Укажите от 2 до 50 участников, включая организатора")
        Integer maxParticipants,
        @NotNull(message = "Укажите дату поездки") LocalDate date) {}
