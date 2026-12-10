package com.hutka.backend.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record TripIssueRequest(
        @NotNull(message = "Выберите причину") Reason reason,
        @NotBlank(message = "Опишите, что случилось")
        @Size(max = 1000, message = "Описание не длиннее 1000 символов") String description,
        @Size(max = 5, message = "Добавьте не более 5 фотографий")
        List<@NotBlank @Size(max = 1024) String> photos) {

    public enum Reason {
        breakdown("Поломка"), damage("Повреждение или ДТП"), access("Проблема с доступом"), other("Другое");

        private final String label;

        Reason(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }
}
