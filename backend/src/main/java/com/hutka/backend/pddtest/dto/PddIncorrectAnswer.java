package com.hutka.backend.pddtest.dto;

import java.util.UUID;

public record PddIncorrectAnswer(UUID questionId, String questionText, String selectedAnswer, String correctAnswer) {}
