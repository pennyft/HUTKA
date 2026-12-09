package com.hutka.backend.weather.dto;

import java.time.Instant;
import java.util.List;

/**
 * Предупреждения для окна поездки (12). partial означает, что прогноз покрывает часть окна.
 * Возможные причины отсутствия данных: beyond_horizon, in_past, insufficient_data.
 */
public record WindowForecast(Instant from, Instant to, boolean available, String unavailableReason,
                             boolean partial, List<HazardWindow> warnings) {}
