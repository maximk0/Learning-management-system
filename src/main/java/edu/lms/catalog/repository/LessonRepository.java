package edu.lms.catalog.repository;

import org.springframework.data.jpa.repository.Query;
import java.util.Optional;
import edu.lms.catalog.entity.Lesson;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LessonRepository extends JpaRepository<Lesson, Long> {
    long countByModuleCourseId(long courseId);

    @Query("select l.module.course.id from Lesson l where l.id = :id")
    Optional<Long> findCourseId(long id);
}
