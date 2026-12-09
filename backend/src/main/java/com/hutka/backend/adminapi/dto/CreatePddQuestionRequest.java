package com.hutka.backend.adminapi.dto;

import com.hutka.backend.pddtest.PddRules;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Соответствие correctIndex списку вариантов проверяет сервис. active по умолчанию true. */
public record CreatePddQuestionRequest(
        @NotBlank(message = "Введите текст вопроса")
        @Size(max = 2000, message = "Текст вопроса не длиннее 2000 символов") String text,
        @NotNull(message = "Введите варианты ответа")
        @Size(min = PddRules.MIN_VARIANTS, max = PddRules.MAX_VARIANTS, message = "Укажите от 2 до 10 вариантов ответа")
        List<@NotBlank(message = "Вариант ответа не может быть пустым")
             @Size(max = 2000, message = "Вариант ответа не длиннее 2000 символов") String> variants,
        @NotNull(message = "Отметьте верный вариант ответа")
        @Min(value = 0, message = "Отметьте верный вариант ответа")
        @Max(value = PddRules.MAX_VARIANTS - 1, message = "Отметьте верный вариант ответа") Integer correctIndex,
        @Size(max = 30, message = "Категория не длиннее 30 символов") String category,
        Boolean active) {}
