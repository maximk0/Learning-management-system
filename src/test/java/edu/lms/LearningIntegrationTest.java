package edu.lms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.*;

import edu.lms.assignments.dto.AssignmentDtos.*;
import edu.lms.common.api.ApiProblem;
import edu.lms.learning.dto.LearningDtos.ReviewInput;
import edu.lms.learning.dto.LearningDtos.SessionInput;
import edu.lms.learning.entity.EnrollmentStatus;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class LearningIntegrationTest extends PlatformTestSupport {
    @Test
    void concurrentEnrollmentKeepsOneRowThenReactivatesItAfterCancellation() throws Exception {
        long course = course().course();
        var requests = concurrently(() -> learning.enroll(student, course), () -> learning.enroll(student, course));
        assertThat(requests).extracting(result -> result.created()).containsExactlyInAnyOrder(true, false);
        long id = requests.get(0).enrollment().id();
        assertThat(requests.get(1).enrollment().id()).isEqualTo(id);
        assertThat(count("enrollments")).isEqualTo(1);
        assertThat(learning.cancel(student, id).status()).isEqualTo(EnrollmentStatus.CANCELLED);
        assertThat(learning.courseEnrollments(teacher, course)).isEmpty();
        assertThat(learning.myEnrollments(student)).isEmpty();
        assertThat(learning.enroll(student, course).enrollment().id()).isEqualTo(id);
        assertThat(learning.courseEnrollments(teacher, course)).hasSize(1);
    }

    @Test
    void enrollmentChecksRoleExistenceAndCourseStatus() {
        long course = course().course();
        assertProblem(NOT_FOUND, () -> learning.enroll(student, -1));
        assertProblem(FORBIDDEN, () -> learning.enroll(teacher, course));
        long id = learning.enroll(student, course).enrollment().id();
        assertProblem(NOT_FOUND, () -> learning.cancel(anotherStudent, id));
        assertProblem(CONFLICT, () -> catalog.delete(teacher, course));
        catalog.archive(teacher, course);
        assertProblem(CONFLICT, () -> learning.enroll(anotherStudent, course));
    }

    @Test
    void concurrentSubmissionKeepsOneSolutionAtTheInclusiveDeadline() throws Exception {
        Fixture course = course();
        long homework = homework(course);
        learning.enroll(student, course.course());
        clock.set(NOW.plusSeconds(60));
        Callable<Integer> send = () -> {
            try {
                assertThat(assignments.submit(student, homework, new SubmissionInput("Solution")).score()).isNull();
                return 201;
            } catch (ApiProblem problem) {
                return problem.status().value();
            }
        };
        assertThat(concurrently(send, send)).containsExactlyInAnyOrder(201, 409);
        assertThat(count("submissions")).isEqualTo(1);
    }

    @Test
    void lateOrCancelledStudentCannotSubmit() {
        Fixture course = course();
        long homework = homework(course);
        long enrollment = learning.enroll(student, course.course()).enrollment().id();
        clock.set(NOW.plusSeconds(61));
        assertProblem(CONFLICT, () -> assignments.submit(student, homework, new SubmissionInput("Late")));
        clock.set(NOW);
        learning.cancel(student, enrollment);
        assertProblem(FORBIDDEN, () -> assignments.submit(student, homework, new SubmissionInput("Cancelled")));
        assertThat(count("submissions")).isZero();
    }

    @Test
    void zeroIsAGradeAndOnlyTheOwnerCanGradeWithinTheMaximum() {
        Fixture course = course();
        long homework = homework(course);
        long enrollment = learning.enroll(student, course.course()).enrollment().id();
        long submission = assignments.submit(student, homework, new SubmissionInput("Private solution")).id();
        assertProblem(NOT_FOUND, () -> assignments.submission(anotherStudent, submission));
        assertProblem(FORBIDDEN, () -> assignments.grade(otherTeacher, submission, new GradeInput(1, null)));
        assertProblem(BAD_REQUEST, () -> assignments.grade(teacher, submission, new GradeInput(-1, null)));
        assertProblem(BAD_REQUEST, () -> assignments.grade(teacher, submission, new GradeInput(11, null)));
        assertThat(assignments.grade(teacher, submission, new GradeInput(0, "Revise")).score()).isZero();
        assertProblem(CONFLICT, () -> assignments.update(teacher, homework,
                new AssignmentInput("Updated", "Content", NOW.plusSeconds(60), 5)));
        assertThatThrownBy(() -> jdbc.update("update submissions set score = 11 where id = ?", submission))
                .isInstanceOf(DataIntegrityViolationException.class);
        learning.cancel(student, enrollment);
        assertThat(assignments.submission(student, submission).score()).isZero();
    }

    @Test
    void lessonProgressIsIdempotentAndReviewRequiresCompletion() {
        Fixture course = course();
        assertProblem(FORBIDDEN, () -> learning.completeLesson(student, course.lesson()));
        learning.enroll(student, course.course());
        assertProblem(CONFLICT, () -> learning.createReview(student, course.course(), new ReviewInput(5, "Good")));
        long completion = learning.completeLesson(student, course.lesson()).id();
        assertThat(learning.completeLesson(student, course.lesson()).id()).isEqualTo(completion);
        assertThat(learning.myProgress(student, course.course()).completed()).isTrue();
        long id = learning.createReview(student, course.course(), new ReviewInput(5, "Good")).id();
        assertProblem(CONFLICT, () -> learning.createReview(student, course.course(), new ReviewInput(5, "Again")));
        learning.updateReview(student, course.course(), new ReviewInput(4, "Updated"));
        assertThat(learning.myReview(student, course.course()).id()).isEqualTo(id);
        assertThat(learning.reviews(null, course.course())).extracting(item -> item.comment()).containsExactly("Updated");
    }

    @Test
    void parallelScheduleChangesCannotOverlapAndAdjacentSessionsAreAllowed() throws Exception {
        long course = course().course();
        var slot = new SessionInput("Workshop", NOW, NOW.plusSeconds(60), "Room", null);
        Callable<Integer> create = () -> {
            try {
                schedule.create(teacher, course, slot);
                return 201;
            } catch (ApiProblem problem) {
                return problem.status().value();
            }
        };
        assertThat(concurrently(create, create)).containsExactlyInAnyOrder(201, 409);
        long next = schedule.create(teacher, course, new SessionInput("Next", NOW.plusSeconds(60),
                NOW.plusSeconds(120), "Room", null)).id();
        assertThat(schedule.list(null, course, NOW.plusSeconds(60), NOW.plusSeconds(120)))
                .extracting(item -> item.id()).containsExactly(next);
        long foreign = course("Other course").course();
        assertProblem(NOT_FOUND, () -> schedule.delete(teacher, foreign, next));
        schedule.delete(teacher, course, next);
        assertThat(schedule.list(null, course, null, null)).hasSize(1);
    }
}
