package edu.lms.catalog.repository;

import edu.lms.catalog.entity.Tag;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TagRepository extends JpaRepository<Tag, Long> {
    List<Tag> findAllByOrderByName();
}
