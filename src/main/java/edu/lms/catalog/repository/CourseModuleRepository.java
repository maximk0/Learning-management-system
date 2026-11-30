package edu.lms.catalog.repository;

import java.util.Optional;
import edu.lms.catalog.entity.CourseModule;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CourseModuleRepository extends JpaRepository<CourseModule, Long> {
    @Query("select distinct m from CourseModule m left join fetch m.lessons where m.course.id = :courseId")
    List<CourseModule> fetchLessons(long courseId);

    @Query("select m.course.id from CourseModule m where m.id = :id")
    Optional<Long> findCourseId(long id);
}
