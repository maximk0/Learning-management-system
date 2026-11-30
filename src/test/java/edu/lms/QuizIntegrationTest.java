package edu.lms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import edu.lms.quizzes.dto.QuizDtos.*;
import edu.lms.quizzes.entity.QuestionType;
import edu.lms.quizzes.entity.QuizStatus;
import edu.lms.quizzes.entity.QuizSubmissionStatus;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class QuizIntegrationTest extends PlatformTestSupport {
    @Test
    void publicationRejectsInvalidQuestionAndAllowsDraftRepair() {
        long module = course().module();
        long id = authoring.create(teacher, module, new QuizInput("Draft", 2)).id();
        assertProblem(CONFLICT, () -> authoring.publish(teacher, id));
        long question = authoring.createQuestion(teacher, id,
                new QuestionInput("Wrong setup", QuestionType.SINGLE_CHOICE, 0)).id();
        option(question, "Correct", true, 0);
        long second = option(question, "Also correct", true, 1);
        assertProblem(CONFLICT, () -> authoring.publish(teacher, id));
        authoring.updateOption(teacher, second, new OptionInput("Incorrect", false, 1));
        assertThat(authoring.publish(teacher, id).status()).isEqualTo(QuizStatus.PUBLISHED);
        assertThat(authoring.unpublish(teacher, id).status()).isEqualTo(QuizStatus.DRAFT);
    }

    @Test
    void concurrentFinalizationStoresOneResultAndReplayCannotChangeIt() throws Exception {
        Fixture course = course();
        QuizFixture quiz = quiz(course);
        learning.enroll(student, course.course());
        long id = attempts.start(student, quiz.id()).attempt().id();
        assertThat(attempts.start(student, quiz.id()).attempt().id()).isEqualTo(id);
        clock.set(NOW.plusSeconds(120));
        var results = concurrently(() -> attempts.submit(student, id, quiz.correctAnswers()),
                () -> attempts.submit(student, id, quiz.correctAnswers()));
        assertThat(results.get(0)).isEqualTo(results.get(1));
        assertThat(results.get(0).score()).isEqualTo(2);
        assertThat(results.get(0).percent()).isEqualTo(100.0);
        assertThat(count("quiz_submissions")).isEqualTo(1);
        assertThat(count("quiz_answers")).isEqualTo(2);
        assertThat(count("quiz_answer_options")).isEqualTo(3);
        assertProblem(CONFLICT, () -> attempts.submit(student, id, new SubmitInput(List.of())));
        assertProblem(CONFLICT, () -> authoring.unpublish(teacher, quiz.id()));
        assertProblem(NOT_FOUND, () -> attempts.attempt(anotherStudent, id));
        assertThat(attempts.quizAttempts(teacher, quiz.id())).hasSize(1);
    }

    @Test
    void partialMultipleAndSkippedSingleReceiveZero() {
        Fixture course = course();
        QuizFixture quiz = quiz(course);
        learning.enroll(student, course.course());
        long id = attempts.start(student, quiz.id()).attempt().id();
        var input = new SubmitInput(List.of(new AnswerInput(quiz.multiple(), List.of(quiz.first()))));
        assertThat(attempts.submit(student, id, input).score()).isZero();
        assertThat(attempts.attempt(student, id).maxScore()).isEqualTo(2);
    }

    @Test
    void invalidAnswersLeaveNoPartialRowsAndCanBeRetried() {
        Fixture course = course();
        QuizFixture quiz = quiz(course);
        QuizFixture foreign = quiz(course("Foreign quiz"));
        learning.enroll(student, course.course());
        long id = attempts.start(student, quiz.id()).attempt().id();
        var invalid = List.of(
                new AnswerInput(foreign.single(), List.of(foreign.singleRight())),
                new AnswerInput(quiz.multiple(), List.of(foreign.singleRight())),
                new AnswerInput(quiz.multiple(), List.of(quiz.first(), quiz.first())),
                new AnswerInput(quiz.single(), List.of(quiz.singleRight(), quiz.singleWrong())));
        for (AnswerInput answer : invalid) {
            assertProblem(BAD_REQUEST, () -> attempts.submit(student, id, new SubmitInput(List.of(answer))));
            assertThat(count("quiz_answers")).isZero();
            assertThat(attempts.attempt(student, id).status()).isEqualTo(QuizSubmissionStatus.IN_PROGRESS);
        }
        assertThat(attempts.submit(student, id, quiz.correctAnswers()).score()).isEqualTo(2);
    }

    @Test
    void lateHttpSubmissionReturnsConflictAndPersistsExpiredState() throws Exception {
        Fixture course = course();
        QuizFixture quiz = quiz(course);
        learning.enroll(student, course.course());
        long id = attempts.start(student, quiz.id()).attempt().id();
        clock.set(NOW.plusSeconds(120).plusNanos(1));
        var session = login("student");
        var token = csrf(session);
        mvc.perform(post("/api/quiz-submissions/{id}/submit", id).session(session)
                        .header(token.get("headerName").asText(), token.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answers\":[]}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"));
        assertThat(attempts.attempt(student, id).status()).isEqualTo(QuizSubmissionStatus.EXPIRED);
        assertThat(count("quiz_answers")).isZero();
    }

    @Test
    void cancellationBlocksNewAttemptsAndInProgressSubmission() {
        Fixture course = course();
        QuizFixture quiz = quiz(course);
        assertProblem(FORBIDDEN, () -> attempts.start(student, quiz.id()));
        long enrollment = learning.enroll(student, course.course()).enrollment().id();
        long id = attempts.start(student, quiz.id()).attempt().id();
        learning.cancel(student, enrollment);
        assertProblem(FORBIDDEN, () -> attempts.start(student, quiz.id()));
        assertProblem(FORBIDDEN, () -> attempts.submit(student, id, quiz.correctAnswers()));
        assertThat(attempts.myAttempts(student)).hasSize(1);
    }
}
