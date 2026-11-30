package edu.lms.learning.repository;

import org.springframework.data.jpa.repository.Query;
import edu.lms.learning.entity.Enrollment;
import edu.lms.learning.entity.EnrollmentStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {
    Optional<Enrollment> findByStudentIdAndCourseId(long studentId, long courseId);
    boolean existsByStudentIdAndCourseIdAndStatus(long studentId, long courseId, EnrollmentStatus status);
    boolean existsByCourseId(long courseId);
    List<Enrollment> findByCourseIdAndStatusOrderById(long courseId, EnrollmentStatus status);
    List<Enrollment> findByStudentIdAndStatusOrderById(long studentId, EnrollmentStatus status);

    @Query("select e.course.id from Enrollment e where e.id = :id")
    Optional<Long> findCourseId(long id);
}
