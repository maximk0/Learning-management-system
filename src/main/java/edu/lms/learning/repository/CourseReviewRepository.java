package edu.lms.learning.repository;

import edu.lms.learning.entity.CourseReview;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseReviewRepository extends JpaRepository<CourseReview, Long> {
    Optional<CourseReview> findByStudentIdAndCourseId(long studentId, long courseId);
    List<CourseReview> findByCourseIdOrderByCreatedAtDescIdDesc(long courseId);
}
