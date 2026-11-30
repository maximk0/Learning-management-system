package edu.lms.quizzes.repository;

import java.util.Optional;
import edu.lms.quizzes.entity.Question;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface QuestionRepository extends JpaRepository<Question, Long> {
    @Query("select distinct q from Question q left join fetch q.options where q.quiz.id = :quizId")
    List<Question> fetchOptions(long quizId);

    @Query("select q.quiz.module.course.id from Question q where q.id = :id")
    Optional<Long> findCourseId(long id);
}
