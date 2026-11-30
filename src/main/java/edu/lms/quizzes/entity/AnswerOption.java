package edu.lms.quizzes.entity;

import edu.lms.common.entity.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "answer_options")
public class AnswerOption extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @Column(nullable = false, length = 3000)
    private String text;

    @Column(nullable = false)
    private boolean correct;

    @Column(nullable = false)
    private int orderIndex;

    protected AnswerOption() {}

    AnswerOption(Question question) {
        this.question = question;
    }

    public Question getQuestion() {
        return question;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public boolean isCorrect() {
        return correct;
    }

    public void setCorrect(boolean correct) {
        this.correct = correct;
    }

    public int getOrderIndex() {
        return orderIndex;
    }

    public void setOrderIndex(int orderIndex) {
        this.orderIndex = orderIndex;
    }

    void detachFromParent() {
        question = null;
    }
}
