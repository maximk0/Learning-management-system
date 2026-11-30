package edu.lms.learning.entity;

import edu.lms.common.entity.BaseEntity;
import jakarta.persistence.*;
import edu.lms.catalog.entity.Lesson;
import edu.lms.users.entity.User;
import java.time.Instant;

@Entity
@Table(name = "lesson_progress")
public class LessonProgress extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lesson_id", nullable = false)
    private Lesson lesson;

    @Column(nullable = false)
    private Instant completedAt;

    protected LessonProgress() {}

    public LessonProgress(User student, Lesson lesson) {
        this.student = student;
        this.lesson = lesson;
    }

    public User getStudent() {
        return student;
    }

    public Lesson getLesson() {
        return lesson;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }
}
