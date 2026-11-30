package edu.lms.assignments.repository;

import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
import edu.lms.assignments.entity.Submission;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {
    boolean existsByIdAndAssignmentLessonModuleCourseId(long id, long courseId);
    boolean existsByStudentIdAndAssignmentId(long studentId, long assignmentId);
    boolean existsByAssignmentIdAndScoreIsNotNull(long assignmentId);
    List<Submission> findByAssignmentIdOrderBySubmittedAtDescIdDesc(long assignmentId);
    List<Submission> findByStudentIdOrderBySubmittedAtDescIdDesc(long studentId);
    List<Submission> findByAssignmentLessonModuleCourseIdOrderBySubmittedAtDescIdDesc(long courseId);

    @Query("select s.assignment.lesson.module.course.id from Submission s where s.id = :id")
    Optional<Long> findCourseId(long id);
}
