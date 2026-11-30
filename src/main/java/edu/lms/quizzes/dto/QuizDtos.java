package edu.lms.quizzes.dto;

import edu.lms.quizzes.entity.QuestionType;
import edu.lms.quizzes.entity.QuizStatus;
import edu.lms.quizzes.entity.QuizSubmissionStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class QuizDtos {
    private QuizDtos() {}

    public record QuizInput(@NotBlank @Size(max = 160) String title,
                            @NotNull @Positive @Max(480) Integer timeLimit) {}

    public record QuestionInput(@NotBlank @Size(max = 3000) String text, @NotNull QuestionType type,
                                @NotNull @PositiveOrZero Integer orderIndex) {}

    public record OptionInput(@NotBlank @Size(max = 3000) String text, @NotNull Boolean correct,
                              @NotNull @PositiveOrZero Integer orderIndex) {}

    public record QuizView(long id, long moduleId, String title, int timeLimit, QuizStatus status) {}

    public record EditorQuestion(long id, long quizId, String text, QuestionType type, int orderIndex,
                                 List<EditorOption> options) {}

    public record EditorOption(long id, long questionId, String text, boolean correct, int orderIndex) {}

    public record StudentQuiz(long id, long moduleId, String title, int timeLimit, List<StudentQuestion> questions) {}

    public record StudentQuestion(long id, String text, QuestionType type, List<StudentOption> options) {}

    public record StudentOption(long id, String text) {}

    public record AnswerInput(@NotNull @Positive Long questionId,
                              @NotNull @Size(max = 100) List<@NotNull @Positive Long> optionIds) {}

    public record SubmitInput(@NotNull @Size(max = 200) List<@NotNull @Valid AnswerInput> answers) {}

    public record AttemptView(long id, long quizId, long studentId, Instant startedAt, Instant deadlineAt,
                              Instant takenAt, Integer score, int maxScore, Double percent, QuizSubmissionStatus status,
                              List<AnswerInput> answers) {}

    public record AttemptStart(AttemptView attempt, boolean created) {}

    public record AttemptWork(AttemptView attempt, StudentQuiz quiz) {}
}
