package edu.lms.quizzes.entity;

import edu.lms.common.entity.BaseEntity;
import jakarta.persistence.*;
import edu.lms.catalog.entity.CourseModule;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "quizzes")
public class Quiz extends BaseEntity {
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "module_id", nullable = false)
    private CourseModule module;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false)
    private int timeLimit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private QuizStatus status;

    @OneToMany(mappedBy = "quiz", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<Question> questions = new ArrayList<>();

    protected Quiz() {}

    public Quiz(CourseModule module) {
        this.module = module;
    }

    public CourseModule getModule() {
        return module;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public int getTimeLimit() {
        return timeLimit;
    }

    public void setTimeLimit(int timeLimit) {
        this.timeLimit = timeLimit;
    }

    public QuizStatus getStatus() {
        return status;
    }

    public void setStatus(QuizStatus status) {
        this.status = status;
    }

    public List<Question> getQuestions() {
        return java.util.Collections.unmodifiableList(questions);
    }

    public Question addQuestion() {
        Question child = new Question(this);
        questions.add(child);
        return child;
    }

    public void removeQuestion(Question child) {
        questions.remove(child);
        child.detachFromParent();
    }
}
