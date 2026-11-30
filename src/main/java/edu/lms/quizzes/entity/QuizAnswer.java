package edu.lms.quizzes.entity;

import edu.lms.common.entity.BaseEntity;
import jakarta.persistence.*;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "quiz_answers")
public class QuizAnswer extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false)
    private QuizSubmission submission;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "quiz_answer_options",
            joinColumns = @JoinColumn(name = "quiz_answer_id"),
            inverseJoinColumns = @JoinColumn(name = "option_id"))
    private Set<AnswerOption> selectedOptions = new LinkedHashSet<>();

    protected QuizAnswer() {}

    public QuizAnswer(QuizSubmission submission, Question question) {
        this.submission = submission;
        this.question = question;
    }

    public QuizSubmission getSubmission() {
        return submission;
    }

    public Question getQuestion() {
        return question;
    }

    public Set<AnswerOption> getSelectedOptions() {
        return java.util.Collections.unmodifiableSet(selectedOptions);
    }

    public void replaceSelectedOptions(Collection<AnswerOption> values) {
        selectedOptions.clear();
        selectedOptions.addAll(values);
    }
}
