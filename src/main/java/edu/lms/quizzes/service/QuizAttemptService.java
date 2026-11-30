package edu.lms.quizzes.service;

import edu.lms.catalog.entity.Course;
import edu.lms.catalog.service.CourseAccess;
import edu.lms.common.api.ApiProblem;
import edu.lms.common.security.Actor;
import edu.lms.learning.service.LearningService;
import edu.lms.quizzes.dto.QuizDtos.*;
import edu.lms.quizzes.entity.*;
import edu.lms.quizzes.repository.QuizRepository;
import edu.lms.quizzes.repository.QuizSubmissionRepository;
import edu.lms.users.entity.Role;
import edu.lms.users.entity.User;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class QuizAttemptService {
    private final CourseAccess access;
    private final QuizRepository quizzes;
    private final QuizSubmissionRepository attempts;
    private final QuizContent content;
    private final Clock clock;

    public QuizAttemptService(CourseAccess access, QuizRepository quizzes, QuizSubmissionRepository attempts,
                              QuizContent content, Clock clock) {
        this.access = access;
        this.quizzes = quizzes;
        this.attempts = attempts;
        this.content = content;
        this.clock = clock;
    }

    @Transactional
    public AttemptStart start(Actor actor, long quizId) {
        Course course = access.lock(quizzes.findCourseId(quizId).orElseThrow(() -> ApiProblem.missing("Quiz")));
        User student = access.requireActiveStudent(course, actor, true);
        QuizSubmission existing = attempts.findByStudentIdAndQuizId(actor.id(), quizId).orElse(null);
        Instant now = clock.instant();
        if (existing != null) {
            expireIfOverdue(existing, now);
            return new AttemptStart(view(existing), false);
        }
        LearningService.requirePublished(course);
        Quiz quiz = content.get(quizId);
        QuizAuthoringService.requirePublished(quiz);

        QuizSubmission attempt = new QuizSubmission(quiz, student);
        Instant started = now.truncatedTo(ChronoUnit.MICROS);
        attempt.setStartedAt(started);
        attempt.setDeadlineAt(started.plus(quiz.getTimeLimit(), ChronoUnit.MINUTES));
        attempt.setMaxScore(quiz.getQuestions().size());
        attempt.setStatus(QuizSubmissionStatus.IN_PROGRESS);
        return new AttemptStart(view(attempts.save(attempt)), true);
    }

    @Transactional
    public AttemptView submit(Actor actor, long id, SubmitInput input) {
        Course course = access.lock(attempts.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Attempt")));
        QuizSubmission attempt = ownAttempt(actor, id);
        Instant now = clock.instant();
        expireIfOverdue(attempt, now);
        if (attempt.getStatus() == QuizSubmissionStatus.EXPIRED) {
            // Return through the transaction boundary so the terminal state commits before HTTP 409.
            return view(attempt);
        }
        Map<Long, Set<Long>> selections = QuizRules.selections(input.answers());
        if (attempt.getStatus() == QuizSubmissionStatus.COMPLETED) {
            requireSameAnswers(attempt, selections);
            return view(attempt);
        }
        access.requireActiveStudent(course, actor, true);
        LearningService.requirePublished(course);
        Quiz quiz = content.fetch(attempt.getQuiz().getId());
        grade(attempt, quiz, selections);
        attempt.setTakenAt(now.truncatedTo(ChronoUnit.MICROS));
        attempt.setStatus(QuizSubmissionStatus.COMPLETED);
        return view(attempt);
    }

    @Transactional
    public AttemptWork work(Actor actor, long id) {
        Course course = access.lock(attempts.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Attempt")));
        QuizSubmission attempt = ownAttempt(actor, id);
        expireIfOverdue(attempt, clock.instant());
        if (attempt.getStatus() != QuizSubmissionStatus.IN_PROGRESS) {
            return new AttemptWork(view(attempt), null);
        }
        access.requireContent(course, actor);
        LearningService.requirePublished(course);
        return new AttemptWork(view(attempt), QuizContent.student(content.fetch(attempt.getQuiz().getId())));
    }

    public AttemptView attempt(Actor actor, long id) {
        QuizSubmission attempt = findAttempt(id);
        if (attempt.getStudent().getId() != actor.id()
                && !access.manages(attempt.getQuiz().getModule().getCourse(), actor)) {
            throw ApiProblem.missing("Attempt");
        }
        return view(attempt);
    }

    public StudentQuiz studentQuiz(Actor actor, long quizId) {
        actor.require(Role.STUDENT);
        Quiz quiz = content.get(quizId);
        Course course = quiz.getModule().getCourse();
        access.requireContent(course, actor);
        LearningService.requirePublished(course);
        QuizAuthoringService.requirePublished(quiz);
        QuizSubmission attempt = attempts.findByStudentIdAndQuizId(actor.id(), quizId)
                .orElseThrow(() -> ApiProblem.conflict("Start the attempt to open the questions"));
        if (attempt.getStatus() != QuizSubmissionStatus.IN_PROGRESS || clock.instant().isAfter(attempt.getDeadlineAt())) {
            throw ApiProblem.conflict("The attempt is no longer open");
        }
        return QuizContent.student(content.fetch(quizId));
    }

    public List<AttemptView> myAttempts(Actor actor) {
        actor.require(Role.STUDENT);
        return attempts.findByStudentIdOrderByStartedAtDescIdDesc(actor.id()).stream().map(QuizAttemptService::view).toList();
    }

    public List<AttemptView> quizAttempts(Actor actor, long quizId) {
        access.requireManager(content.get(quizId).getModule().getCourse(), actor);
        return attempts.findByQuizIdOrderByStartedAtDescIdDesc(quizId).stream().map(QuizAttemptService::view).toList();
    }

    private QuizSubmission ownAttempt(Actor actor, long id) {
        actor.require(Role.STUDENT);
        QuizSubmission attempt = findAttempt(id);
        if (attempt.getStudent().getId() != actor.id()) {
            throw ApiProblem.missing("Attempt");
        }
        return attempt;
    }

    private QuizSubmission findAttempt(long id) {
        return attempts.findById(id).orElseThrow(() -> ApiProblem.missing("Attempt"));
    }

    private static void expireIfOverdue(QuizSubmission attempt, Instant now) {
        if (attempt.getStatus() == QuizSubmissionStatus.IN_PROGRESS && now.isAfter(attempt.getDeadlineAt())) {
            attempt.setStatus(QuizSubmissionStatus.EXPIRED);
        }
    }

    private static void requireSameAnswers(QuizSubmission attempt, Map<Long, Set<Long>> selections) {
        Map<Long, Set<Long>> saved = new HashMap<>();
        attempt.getAnswers().forEach(answer -> saved.put(answer.getQuestion().getId(), optionIds(answer)));
        if (!saved.equals(selections)) {
            throw ApiProblem.conflict("The attempt has already been submitted with different answers");
        }
    }

    private static void grade(QuizSubmission attempt, Quiz quiz, Map<Long, Set<Long>> selections) {
        Map<Long, Question> questions = quiz.getQuestions().stream()
                .collect(Collectors.toMap(Question::getId, Function.identity()));
        if (!questions.keySet().containsAll(selections.keySet())) {
            throw ApiProblem.invalid("A question does not belong to this quiz");
        }
        int score = 0;
        for (Question question : quiz.getQuestions()) {
            if (!selections.containsKey(question.getId())) {
                continue;
            }
            Set<Long> ids = selections.get(question.getId());
            if (question.getType() == QuestionType.SINGLE_CHOICE && ids.size() > 1) {
                throw ApiProblem.invalid("A single-choice question allows at most one selection");
            }
            List<AnswerOption> chosen = new ArrayList<>();
            Set<Long> correct = question.getOptions().stream().filter(AnswerOption::isCorrect)
                    .map(AnswerOption::getId).collect(Collectors.toSet());
            question.getOptions().stream().filter(option -> ids.contains(option.getId())).forEach(chosen::add);
            if (chosen.size() != ids.size()) {
                throw ApiProblem.invalid("A selected option does not belong to the question");
            }
            score += QuizRules.points(correct, ids);
            attempt.addQuizAnswer(question).replaceSelectedOptions(chosen);
        }
        attempt.setScore(score);
    }

    private static Set<Long> optionIds(QuizAnswer answer) {
        return answer.getSelectedOptions().stream().map(AnswerOption::getId).collect(Collectors.toSet());
    }

    private static AttemptView view(QuizSubmission attempt) {
        Integer score = attempt.getScore();
        List<AnswerInput> answers = attempt.getAnswers().stream().map(answer ->
                new AnswerInput(answer.getQuestion().getId(), optionIds(answer).stream().sorted().toList()))
                .sorted(Comparator.comparingLong(AnswerInput::questionId)).toList();
        return new AttemptView(attempt.getId(), attempt.getQuiz().getId(), attempt.getStudent().getId(),
                attempt.getStartedAt(), attempt.getDeadlineAt(), attempt.getTakenAt(), score, attempt.getMaxScore(),
                score == null ? null : 100.0 * score / attempt.getMaxScore(), attempt.getStatus(), answers);
    }
}
