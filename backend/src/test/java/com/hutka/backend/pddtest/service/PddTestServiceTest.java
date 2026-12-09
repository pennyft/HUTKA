package com.hutka.backend.pddtest.service;

import com.hutka.backend.auth.User;
import com.hutka.backend.auth.enums.VerificationStatus;
import com.hutka.backend.pddtest.PddDiscountRepository;
import com.hutka.backend.pddtest.PddJson;
import com.hutka.backend.pddtest.PddQuestion;
import com.hutka.backend.pddtest.PddQuestionRepository;
import com.hutka.backend.pddtest.PddRules;
import com.hutka.backend.pddtest.PddTestAttempt;
import com.hutka.backend.pddtest.PddTestAttemptRepository;
import com.hutka.backend.pddtest.PddUserLockRepository;
import com.hutka.backend.pddtest.dto.PddAnswerItem;
import com.hutka.backend.pddtest.dto.PddTestStartResponse;
import com.hutka.backend.pddtest.dto.SubmitAnswersRequest;
import com.hutka.backend.pddtest.enums.PddAttemptStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PddTestServiceTest {
    private final UUID userId = UUID.randomUUID();
    private final UUID attemptId = UUID.randomUUID();
    private final PddUserLockRepository userLock = mock(PddUserLockRepository.class);
    private final PddQuestionRepository questions = mock(PddQuestionRepository.class);
    private final PddTestAttemptRepository attempts = mock(PddTestAttemptRepository.class);
    private final PddDiscountRepository discounts = mock(PddDiscountRepository.class);
    private final PddTestService service = new PddTestService(userLock, questions, attempts, discounts);

    private final List<PddQuestion> original = IntStream.range(0, PddRules.QUESTIONS_PER_ATTEMPT)
            .mapToObj(index -> PddQuestion.builder().id(UUID.randomUUID()).text("Question " + index)
                    .variantsJson(PddJson.write(List.of("Incorrect", "Correct", "Another incorrect answer")))
                    .correctIndex(1).build())
            .toList();

    @BeforeEach
    void acceptAndPersistAttempt() {
        User user = new User();
        user.setVerificationStatus(VerificationStatus.verified);
        when(userLock.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
        when(discounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void resumesWithIssuedQuestionsAfterTheirBankEntriesChange() {
        PddTestStartResponse issued = startAndEditQuestionBank();
        assertThat(service.start(userId).questions()).containsExactlyElementsOf(issued.questions());
    }

    @Test
    void scoresAnswersAgainstIssuedVariantsAndCorrectIndices() {
        startAndEditQuestionBank();
        List<PddAnswerItem> answers = original.stream()
                .map(question -> new PddAnswerItem(question.getId(), 1))
                .toList();
        assertThat(service.submit(userId, new SubmitAnswersRequest(attemptId, answers)).errorsCount()).isZero();
    }

    private PddTestStartResponse startAndEditQuestionBank() {
        when(questions.findRandomActive(PddRules.QUESTIONS_PER_ATTEMPT)).thenReturn(original);
        List<UUID> ids = original.stream().map(PddQuestion::getId).toList();
        when(questions.findAllById(ids)).thenReturn(original);
        when(attempts.save(any())).thenAnswer(invocation -> {
            PddTestAttempt attempt = invocation.getArgument(0);
            attempt.setId(attemptId);
            when(attempts.findByUserIdAndStatus(userId, PddAttemptStatus.in_progress)).thenReturn(List.of(attempt));
            when(attempts.findByIdAndUserId(attemptId, userId)).thenReturn(Optional.of(attempt));
            return attempt;
        });
        PddTestStartResponse issued = service.start(userId);
        original.get(0).setCorrectIndex(0);
        original.get(0).setText("Edited question");
        original.get(0).setVariantsJson(PddJson.write(List.of("Correct", "Incorrect")));
        when(questions.findAllById(ids)).thenReturn(original.subList(0, original.size() - 1));
        return issued;
    }
}
