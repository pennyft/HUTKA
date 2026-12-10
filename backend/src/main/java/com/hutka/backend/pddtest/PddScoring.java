package com.hutka.backend.pddtest;

import java.util.List;
import java.util.Map;
import java.util.UUID;


public final class PddScoring {

    private PddScoring() {}


    public static List<UUID> incorrectQuestionIds(List<UUID> issuedQuestionIds, Map<UUID, Integer> correctIndexById,
                                                  Map<UUID, Integer> answers) {
        return issuedQuestionIds.stream().filter(id -> {
            Integer correct = correctIndexById.get(id);
            return correct != null && !correct.equals(answers.get(id));
        }).toList();
    }
}
