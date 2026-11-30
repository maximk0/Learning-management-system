package edu.lms.quizzes.entity;

import edu.lms.common.entity.BaseEntity;
import jakarta.persistence.*;
import edu.lms.users.entity.User;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "quiz_submissions")
public class QuizSubmission extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(nullable = false)
    private Instant startedAt;

    @Column(nullable = false)
    private Instant deadlineAt;

    private Instant takenAt;

    private Integer score;

    @Column(nullable = false)
    private int maxScore;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private QuizSubmissionStatus status;

    @OneToMany(mappedBy = "submission", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<QuizAnswer> answers = new ArrayList<>();

    protected QuizSubmission() {}

    public QuizSubmission(Quiz quiz, User student) {
        this.quiz = quiz;
        this.student = student;
    }

    public Quiz getQuiz() {
        return quiz;
    }

    public User getStudent() {
        return student;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getDeadlineAt() {
        return deadlineAt;
    }

    public void setDeadlineAt(Instant deadlineAt) {
        this.deadlineAt = deadlineAt;
    }

    public Instant getTakenAt() {
        return takenAt;
    }

    public void setTakenAt(Instant takenAt) {
        this.takenAt = takenAt;
    }

    public Integer getScore() {
        return score;
    }

    public void setScore(Integer score) {
        this.score = score;
    }

    public int getMaxScore() {
        return maxScore;
    }

    public void setMaxScore(int maxScore) {
        this.maxScore = maxScore;
    }

    public QuizSubmissionStatus getStatus() {
        return status;
    }

    public void setStatus(QuizSubmissionStatus status) {
        this.status = status;
    }

    public List<QuizAnswer> getAnswers() {
        return java.util.Collections.unmodifiableList(answers);
    }

    public QuizAnswer addQuizAnswer(Question question) {
        QuizAnswer child = new QuizAnswer(this, question);
        answers.add(child);
        return child;
    }
}
