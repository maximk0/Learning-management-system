package edu.lms.assignments.repository;

import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
import edu.lms.assignments.entity.Assignment;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    List<Assignment> findByLessonIdOrderByDueDateAscIdAsc(long lessonId);

    @Query("select a.lesson.module.course.id from Assignment a where a.id = :id")
    Optional<Long> findCourseId(long id);
}
