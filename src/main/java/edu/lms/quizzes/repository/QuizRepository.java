package edu.lms.quizzes.repository;

import edu.lms.quizzes.entity.Quiz;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface QuizRepository extends JpaRepository<Quiz, Long> {
    Optional<Quiz> findByModuleId(long moduleId);

    @Query("select distinct q from Quiz q left join fetch q.questions where q.id = :id")
    Optional<Quiz> fetchQuestions(long id);

    @Query("select q.module.course.id from Quiz q where q.id = :id")
    Optional<Long> findCourseId(long id);
}
