package edu.lms.learning.repository;

import edu.lms.learning.entity.CourseSession;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CourseSessionRepository extends JpaRepository<CourseSession, Long> {
    @Query("""
            select s from CourseSession s where s.course.id = :courseId
            and s.endsAt > coalesce(:fromTime, s.startsAt)
            and s.startsAt < coalesce(:toTime, s.endsAt)
            order by s.startsAt, s.id
            """)
    List<CourseSession> findInPeriod(long courseId, Instant fromTime, Instant toTime);

    boolean existsByCourseIdAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
            long courseId, Instant endsAt, Instant startsAt, long id);
}
