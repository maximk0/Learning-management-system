package edu.lms.catalog.repository;

import edu.lms.catalog.entity.Course;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CourseRepository extends JpaRepository<Course, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Course c where c.id = :id")
    Optional<Course> lockById(long id);

    boolean existsByTeacherId(long teacherId);

    @Query(value = """
            select c.id from Course c
            where (c.status <> edu.lms.catalog.entity.CourseStatus.DRAFT or :admin = true or c.teacher.id = :owner)
              and (:search = '' or locate(:search, lower(c.title)) > 0
                   or locate(:search, lower(c.description)) > 0)
              and (:category is null or c.category.id = :category)
              and (:teacher is null or c.teacher.id = :teacher)
              and (:tag is null or exists (select t.id from Course c2 join c2.tags t
                   where c2.id = c.id and t.id = :tag))
            """)
    Page<Long> findPage(String search, Long category, Long teacher, Long tag, boolean admin, long owner,
                        Pageable pageable);

    @Query("""
            select distinct c from Course c join fetch c.category join fetch c.teacher
            left join fetch c.tags where c.id in :ids
            """)
    List<Course> fetchSummaries(Collection<Long> ids);

    @Query("select distinct c from Course c left join fetch c.modules where c.id = :id")
    Optional<Course> fetchModules(long id);

}
