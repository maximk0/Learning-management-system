package edu.lms.quizzes.service;

import edu.lms.catalog.entity.Course;
import edu.lms.catalog.entity.CourseModule;
import edu.lms.catalog.repository.CourseModuleRepository;
import edu.lms.catalog.service.CourseAccess;
import edu.lms.common.api.ApiProblem;
import edu.lms.common.security.Actor;
import edu.lms.quizzes.dto.QuizDtos.*;
import edu.lms.quizzes.entity.*;
import edu.lms.quizzes.repository.*;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class QuizAuthoringService {
    private final CourseAccess access;
    private final CourseModuleRepository modules;
    private final QuizRepository quizzes;
    private final QuestionRepository questions;
    private final AnswerOptionRepository options;
    private final QuizSubmissionRepository attempts;
    private final QuizContent content;

    public QuizAuthoringService(CourseAccess access, CourseModuleRepository modules, QuizRepository quizzes,
                               QuestionRepository questions, AnswerOptionRepository options,
                               QuizSubmissionRepository attempts, QuizContent content) {
        this.access = access;
        this.modules = modules;
        this.quizzes = quizzes;
        this.questions = questions;
        this.options = options;
        this.attempts = attempts;
        this.content = content;
    }

    public QuizView moduleQuiz(Actor actor, long moduleId) {
        CourseModule module = requireModule(moduleId);
        Quiz quiz = quizzes.findByModuleId(moduleId).orElseThrow(() -> ApiProblem.missing("Quiz"));
        requireReadable(actor, quiz, module.getCourse());
        return QuizContent.summary(quiz);
    }

    public QuizView quiz(Actor actor, long quizId) {
        Quiz quiz = content.get(quizId);
        requireReadable(actor, quiz, quiz.getModule().getCourse());
        return QuizContent.summary(quiz);
    }

    public List<EditorQuestion> questions(Actor actor, long quizId) {
        Quiz quiz = content.fetch(quizId);
        access.requireManager(quiz.getModule().getCourse(), actor);
        return quiz.getQuestions().stream().map(QuizContent::editorQuestion).toList();
    }

    public EditorQuestion question(Actor actor, long id) {
        Question question = requireQuestion(id);
        access.requireManager(question.getQuiz().getModule().getCourse(), actor);
        return QuizContent.editorQuestion(question);
    }

    public EditorOption option(Actor actor, long id) {
        AnswerOption option = requireOption(id);
        access.requireManager(option.getQuestion().getQuiz().getModule().getCourse(), actor);
        return QuizContent.editorOption(option);
    }

    @Transactional
    public QuizView create(Actor actor, long moduleId, QuizInput input) {
        writable(actor, modules.findCourseId(moduleId).orElseThrow(() -> ApiProblem.missing("Module")));
        if (quizzes.findByModuleId(moduleId).isPresent()) {
            throw ApiProblem.conflict("This module already has a quiz");
        }
        Quiz quiz = new Quiz(requireModule(moduleId));
        quiz.setStatus(QuizStatus.DRAFT);
        apply(quiz, input);
        return QuizContent.summary(quizzes.save(quiz));
    }

    @Transactional
    public QuizView update(Actor actor, long id, QuizInput input) {
        writable(actor, quizzes.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Quiz")));
        Quiz quiz = content.get(id);
        requireDraft(quiz);
        apply(quiz, input);
        return QuizContent.summary(quiz);
    }

    @Transactional
    public void delete(Actor actor, long id) {
        writable(actor, quizzes.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Quiz")));
        Quiz quiz = content.get(id);
        requireDraft(quiz);
        quizzes.delete(quiz);
    }

    @Transactional
    public QuizView publish(Actor actor, long id) {
        writable(actor, quizzes.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Quiz")));
        Quiz quiz = content.fetch(id);
        if (quiz.getQuestions().isEmpty() || quiz.getQuestions().size() > 200) {
            throw ApiProblem.conflict("A quiz must contain between 1 and 200 questions");
        }
        for (Question question : quiz.getQuestions()) {
            long correct = question.getOptions().stream().filter(AnswerOption::isCorrect).count();
            if (!QuizRules.publishable(question.getType(), question.getOptions().size(), correct)) {
                throw ApiProblem.conflict("Question " + question.getId() + " has invalid answer options");
            }
        }
        quiz.setStatus(QuizStatus.PUBLISHED);
        return QuizContent.summary(quiz);
    }

    @Transactional
    public QuizView unpublish(Actor actor, long id) {
        writable(actor, quizzes.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Quiz")));
        Quiz quiz = content.get(id);
        if (attempts.existsByQuizId(id)) {
            throw ApiProblem.conflict("A quiz with attempts cannot be changed");
        }
        quiz.setStatus(QuizStatus.DRAFT);
        return QuizContent.summary(quiz);
    }

    @Transactional
    public EditorQuestion createQuestion(Actor actor, long quizId, QuestionInput input) {
        writable(actor, quizzes.findCourseId(quizId).orElseThrow(() -> ApiProblem.missing("Quiz")));
        Quiz quiz = content.get(quizId);
        requireDraft(quiz);
        Question question = quiz.addQuestion();
        apply(question, input);
        return QuizContent.editorQuestion(questions.save(question));
    }

    @Transactional
    public EditorQuestion updateQuestion(Actor actor, long id, QuestionInput input) {
        writable(actor, questions.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Question")));
        Question question = requireQuestion(id);
        requireDraft(question.getQuiz());
        apply(question, input);
        return QuizContent.editorQuestion(question);
    }

    @Transactional
    public void deleteQuestion(Actor actor, long id) {
        writable(actor, questions.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Question")));
        Question question = requireQuestion(id);
        requireDraft(question.getQuiz());
        question.getQuiz().removeQuestion(question);
    }

    @Transactional
    public EditorOption createOption(Actor actor, long questionId, OptionInput input) {
        writable(actor, questions.findCourseId(questionId).orElseThrow(() -> ApiProblem.missing("Question")));
        Question question = requireQuestion(questionId);
        requireDraft(question.getQuiz());
        AnswerOption option = question.addAnswerOption();
        apply(option, input);
        return QuizContent.editorOption(options.save(option));
    }

    @Transactional
    public EditorOption updateOption(Actor actor, long id, OptionInput input) {
        writable(actor, options.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Option")));
        AnswerOption option = requireOption(id);
        requireDraft(option.getQuestion().getQuiz());
        apply(option, input);
        return QuizContent.editorOption(option);
    }

    @Transactional
    public void deleteOption(Actor actor, long id) {
        writable(actor, options.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Option")));
        AnswerOption option = requireOption(id);
        requireDraft(option.getQuestion().getQuiz());
        option.getQuestion().removeAnswerOption(option);
    }

    private void requireReadable(Actor actor, Quiz quiz, Course course) {
        access.requireContent(course, actor);
        if (quiz.getStatus() == QuizStatus.DRAFT && !access.manages(course, actor)) {
            throw ApiProblem.missing("Quiz");
        }
    }

    private void writable(Actor actor, long courseId) {
        Course course = access.lock(courseId);
        access.requireManager(course, actor);
        access.requireEditable(course);
    }

    private static void requireDraft(Quiz quiz) {
        if (quiz.getStatus() != QuizStatus.DRAFT) {
            throw ApiProblem.conflict("Only a draft quiz can be edited");
        }
    }

    static void requirePublished(Quiz quiz) {
        if (quiz.getStatus() != QuizStatus.PUBLISHED) {
            throw ApiProblem.conflict("The quiz is not published");
        }
    }

    private CourseModule requireModule(long id) {
        return modules.findById(id).orElseThrow(() -> ApiProblem.missing("Module"));
    }

    private Question requireQuestion(long id) {
        return questions.findById(id).orElseThrow(() -> ApiProblem.missing("Question"));
    }

    private AnswerOption requireOption(long id) {
        return options.findById(id).orElseThrow(() -> ApiProblem.missing("Option"));
    }

    private static void apply(Quiz quiz, QuizInput input) {
        quiz.setTitle(input.title().strip());
        quiz.setTimeLimit(input.timeLimit());
    }

    private static void apply(Question question, QuestionInput input) {
        question.setText(input.text().strip());
        question.setType(input.type());
        question.setOrderIndex(input.orderIndex());
    }

    private static void apply(AnswerOption option, OptionInput input) {
        option.setText(input.text().strip());
        option.setCorrect(input.correct());
        option.setOrderIndex(input.orderIndex());
    }
}
