package edu.lms.learning.repository;

import edu.lms.learning.entity.LessonProgress;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LessonProgressRepository extends JpaRepository<LessonProgress, Long> {
    Optional<LessonProgress> findByStudentIdAndLessonId(long studentId, long lessonId);
    long countByStudentIdAndLessonModuleCourseId(long studentId, long courseId);
}
