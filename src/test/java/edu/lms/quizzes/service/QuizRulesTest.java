package edu.lms.quizzes.service;

import static edu.lms.quizzes.entity.QuestionType.MULTIPLE_CHOICE;
import static edu.lms.quizzes.entity.QuestionType.SINGLE_CHOICE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.lms.common.api.ApiProblem;
import edu.lms.quizzes.dto.QuizDtos.AnswerInput;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class QuizRulesTest {
    @Test
    void singleChoiceNeedsOneCorrectAndOneIncorrectOption() {
        assertThat(QuizRules.publishable(SINGLE_CHOICE, 2, 1)).isTrue();
        assertThat(QuizRules.publishable(SINGLE_CHOICE, 3, 2)).isFalse();
        assertThat(QuizRules.publishable(SINGLE_CHOICE, 1, 1)).isFalse();
    }

    @Test
    void multipleChoiceNeedsCorrectAndIncorrectOptions() {
        assertThat(QuizRules.publishable(MULTIPLE_CHOICE, 3, 2)).isTrue();
        assertThat(QuizRules.publishable(MULTIPLE_CHOICE, 2, 2)).isFalse();
        assertThat(QuizRules.publishable(MULTIPLE_CHOICE, 2, 0)).isFalse();
        assertThat(QuizRules.publishable(MULTIPLE_CHOICE, 101, 1)).isFalse();
    }

    @Test
    void onlyExactUnorderedSetsEarnPoints() {
        assertThat(QuizRules.points(Set.of(1L, 2L), Set.of(2L, 1L))).isEqualTo(1);
        assertThat(QuizRules.points(Set.of(1L, 2L), Set.of(1L))).isZero();
        assertThat(QuizRules.points(Set.of(1L, 2L), Set.of(1L, 2L, 3L))).isZero();
        assertThat(QuizRules.points(Set.of(1L, 2L), Set.of())).isZero();
    }

    @Test
    void duplicateQuestionsAndOptionsAreRejected() {
        assertThatThrownBy(() -> QuizRules.selections(List.of(
                new AnswerInput(1L, List.of(2L)), new AnswerInput(1L, List.of(3L)))))
                .isInstanceOf(ApiProblem.class).hasMessageContaining("only once");
        assertThatThrownBy(() -> QuizRules.selections(List.of(new AnswerInput(1L, List.of(2L, 2L)))))
                .isInstanceOf(ApiProblem.class).hasMessageContaining("only once");
    }
}
