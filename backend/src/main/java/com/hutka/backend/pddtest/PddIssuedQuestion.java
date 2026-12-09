package com.hutka.backend.pddtest;

import java.util.List;
import java.util.UUID;

public record PddIssuedQuestion(UUID id, String text, List<String> variants, int correctIndex) {
    public PddIssuedQuestion {
        variants = List.copyOf(variants);
    }

    public static PddIssuedQuestion from(PddQuestion question) {
        return new PddIssuedQuestion(question.getId(), question.getText(), question.variants(), question.getCorrectIndex());
    }
}
