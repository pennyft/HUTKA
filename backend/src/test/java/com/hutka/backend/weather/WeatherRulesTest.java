package com.hutka.backend.weather;

import com.hutka.backend.weather.enums.WeatherHazard;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WeatherRulesTest {
    private static final Instant NOW = Instant.parse("2026-10-20T10:00:00Z");

    @Test
    void doesNotClaimAvailabilityWhenNoHourlyForecastOverlapsTheTrip() {
        var hours = List.of(new WeatherData.HourPoint(NOW, 0, null, null, 0.0, 2000.0));
        var window = WeatherRules.window(hours, NOW.plusSeconds(3600), NOW.plusSeconds(7200),
                NOW, WeatherRules.Thresholds.DEFAULT);

        assertThat(window.available()).isFalse();
    }

    @Test
    void reportsPartialCoverageAndKeepsHazardsInsideTheForecastHorizon() {
        Instant horizon = NOW.plus(WeatherRules.HORIZON);
        Instant tripStart = horizon.minus(30, ChronoUnit.MINUTES);
        var hours = List.of(
                new WeatherData.HourPoint(horizon.minus(1, ChronoUnit.HOURS), 95, null, null, null, null),
                new WeatherData.HourPoint(horizon, 0, null, null, 90.0, null));
        var window = WeatherRules.window(hours, tripStart, horizon.plus(1, ChronoUnit.HOURS),
                NOW, WeatherRules.Thresholds.DEFAULT);

        assertThat(window.partial()).isTrue();
        assertThat(window.warnings()).containsExactly(
                new WeatherRules.Warning(WeatherHazard.thunderstorm, tripStart, horizon));
    }

    @Test
    void reportsPartialCoverageIfTheProviderDoesNotCoverAllSelectedHours() {
        var hours = List.of(new WeatherData.HourPoint(NOW, 0, null, null, 0.0, 2000.0));
        var window = WeatherRules.window(hours, NOW, NOW.plus(2, ChronoUnit.HOURS),
                NOW, WeatherRules.Thresholds.DEFAULT);

        assertThat(window.available()).isTrue();
        assertThat(window.partial()).isTrue();
        assertThat(window.warnings()).isEmpty();
    }
}
