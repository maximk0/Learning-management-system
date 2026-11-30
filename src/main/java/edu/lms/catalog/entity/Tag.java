package edu.lms.catalog.entity;

import edu.lms.common.entity.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "tags")
public class Tag extends BaseEntity {
    @Column(nullable = false, length = 100)
    private String name;

    public Tag() {}

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
