package edu.lms.quizzes.repository;

import org.springframework.data.jpa.repository.Query;
import edu.lms.quizzes.entity.QuizSubmission;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizSubmissionRepository extends JpaRepository<QuizSubmission, Long> {
    boolean existsByQuizId(long quizId);
    Optional<QuizSubmission> findByStudentIdAndQuizId(long studentId, long quizId);
    List<QuizSubmission> findByStudentIdOrderByStartedAtDescIdDesc(long studentId);
    List<QuizSubmission> findByQuizIdOrderByStartedAtDescIdDesc(long quizId);

    @Query("select s.quiz.module.course.id from QuizSubmission s where s.id = :id")
    Optional<Long> findCourseId(long id);
}
