package edu.lms.quizzes.service;

import edu.lms.common.api.ApiProblem;
import edu.lms.quizzes.dto.QuizDtos.AnswerInput;
import edu.lms.quizzes.entity.QuestionType;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class QuizRules {
    private QuizRules() {}

    static boolean publishable(QuestionType type, int options, long correct) {
        return options >= 2 && options <= 100 && correct > 0 && correct < options
                && (type == QuestionType.MULTIPLE_CHOICE || correct == 1);
    }

    static Map<Long, Set<Long>> selections(List<AnswerInput> answers) {
        Map<Long, Set<Long>> selections = new HashMap<>();
        for (AnswerInput answer : answers) {
            Set<Long> ids = new HashSet<>(answer.optionIds());
            if (ids.size() != answer.optionIds().size() || selections.putIfAbsent(answer.questionId(), ids) != null) {
                throw ApiProblem.invalid("Each question and each selected option may appear only once");
            }
        }
        return selections;
    }

    static int points(Set<Long> expected, Set<Long> selected) {
        return expected.equals(selected) ? 1 : 0;
    }
}
