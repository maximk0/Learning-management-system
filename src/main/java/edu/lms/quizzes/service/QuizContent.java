package edu.lms.quizzes.service;

import edu.lms.common.api.ApiProblem;
import edu.lms.quizzes.dto.QuizDtos.*;
import edu.lms.quizzes.entity.AnswerOption;
import edu.lms.quizzes.entity.Question;
import edu.lms.quizzes.entity.Quiz;
import edu.lms.quizzes.repository.QuestionRepository;
import edu.lms.quizzes.repository.QuizRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(propagation = Propagation.MANDATORY)
public class QuizContent {
    private final QuizRepository quizzes;
    private final QuestionRepository questions;

    public QuizContent(QuizRepository quizzes, QuestionRepository questions) {
        this.quizzes = quizzes;
        this.questions = questions;
    }

    public Quiz get(long quizId) {
        return quizzes.findById(quizId).orElseThrow(() -> ApiProblem.missing("Quiz"));
    }

    public Quiz fetch(long quizId) {
        Quiz quiz = quizzes.fetchQuestions(quizId).orElseThrow(() -> ApiProblem.missing("Quiz"));
        questions.fetchOptions(quizId);
        return quiz;
    }

    public static StudentQuiz student(Quiz quiz) {
        return new StudentQuiz(quiz.getId(), quiz.getModule().getId(), quiz.getTitle(), quiz.getTimeLimit(),
                quiz.getQuestions().stream().map(QuizContent::studentQuestion).toList());
    }

    private static StudentQuestion studentQuestion(Question question) {
        return new StudentQuestion(question.getId(), question.getText(), question.getType(),
                question.getOptions().stream().map(option -> new StudentOption(option.getId(), option.getText())).toList());
    }

    public static QuizView summary(Quiz quiz) {
        return new QuizView(quiz.getId(), quiz.getModule().getId(), quiz.getTitle(), quiz.getTimeLimit(), quiz.getStatus());
    }

    public static EditorQuestion editorQuestion(Question question) {
        return new EditorQuestion(question.getId(), question.getQuiz().getId(), question.getText(), question.getType(),
                question.getOrderIndex(), question.getOptions().stream().map(QuizContent::editorOption).toList());
    }

    public static EditorOption editorOption(AnswerOption option) {
        return new EditorOption(option.getId(), option.getQuestion().getId(), option.getText(), option.isCorrect(),
                option.getOrderIndex());
    }
}
