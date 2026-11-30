package edu.lms.quizzes.repository;

import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
import edu.lms.quizzes.entity.AnswerOption;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnswerOptionRepository extends JpaRepository<AnswerOption, Long> {

    @Query("select o.question.quiz.module.course.id from AnswerOption o where o.id = :id")
    Optional<Long> findCourseId(long id);
}
