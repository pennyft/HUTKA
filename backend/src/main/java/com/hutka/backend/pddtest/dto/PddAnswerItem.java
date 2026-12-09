package com.hutka.backend.pddtest.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;


public record PddAnswerItem(
        @NotNull(message = "Укажите вопрос") UUID questionId,
        @NotNull(message = "Укажите вариант ответа")
        @Min(value = 0, message = "Номер варианта ответа не может быть отрицательным") Integer answerIndex) {}
