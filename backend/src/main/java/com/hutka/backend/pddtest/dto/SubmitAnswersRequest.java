package com.hutka.backend.pddtest.dto;

import com.hutka.backend.pddtest.PddRules;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;


public record SubmitAnswersRequest(
        @NotNull(message = "Укажите идентификатор попытки") UUID attemptId,
        @NotNull(message = "Укажите список ответов")
        @Size(max = PddRules.QUESTIONS_PER_ATTEMPT, message = "Слишком много ответов")
        List<@NotNull(message = "Укажите ответ") @Valid PddAnswerItem> answers
) {}
