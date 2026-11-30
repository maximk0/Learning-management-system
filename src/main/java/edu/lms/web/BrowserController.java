package edu.lms.web;

import edu.lms.assignments.dto.AssignmentDtos.GradeInput;
import edu.lms.assignments.dto.AssignmentDtos.SubmissionInput;
import edu.lms.assignments.service.AssignmentService;
import edu.lms.catalog.dto.CatalogDtos.CourseView;
import edu.lms.catalog.dto.CatalogDtos.LessonView;
import edu.lms.catalog.entity.CourseStatus;
import edu.lms.catalog.service.CatalogService;
import edu.lms.common.api.ApiProblem;
import edu.lms.common.security.Actor;
import edu.lms.common.security.CurrentActor;
import edu.lms.learning.entity.EnrollmentStatus;
import edu.lms.learning.service.LearningService;
import edu.lms.learning.service.ScheduleService;
import edu.lms.quizzes.dto.QuizDtos.AnswerInput;
import edu.lms.quizzes.dto.QuizDtos.AttemptView;
import edu.lms.quizzes.dto.QuizDtos.SubmitInput;
import edu.lms.quizzes.entity.QuizSubmissionStatus;
import edu.lms.quizzes.service.QuizAttemptService;
import edu.lms.quizzes.service.QuizAuthoringService;
import edu.lms.users.dto.UserDtos.Registration;
import edu.lms.users.entity.Role;
import edu.lms.users.service.UserService;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class BrowserController {
    private final CurrentActor currentActor;
    private final UserService users;
    private final CatalogService catalog;
    private final LearningService learning;
    private final ScheduleService schedule;
    private final AssignmentService assignments;
    private final QuizAuthoringService authoring;
    private final QuizAttemptService attempts;
    private final Validator validator;

    public BrowserController(CurrentActor currentActor, UserService users, CatalogService catalog,
                             LearningService learning, ScheduleService schedule, AssignmentService assignments,
                             QuizAuthoringService authoring, QuizAttemptService attempts, Validator validator) {
        this.currentActor = currentActor;
        this.users = users;
        this.catalog = catalog;
        this.learning = learning;
        this.schedule = schedule;
        this.assignments = assignments;
        this.authoring = authoring;
        this.attempts = attempts;
        this.validator = validator;
    }

    @ModelAttribute("viewer")
    Actor viewer() {
        return currentActor.optional();
    }

    @GetMapping("/")
    String catalog(@RequestParam(defaultValue = "") String search,
                   @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("courses", catalog.page(currentActor.optional(), search, null, null, null, page, 12, "title", false));
        model.addAttribute("search", search);
        return "catalog";
    }

    @GetMapping("/login")
    String login() {
        return "login";
    }

    @GetMapping("/register")
    String registration() {
        return "register";
    }

    @PostMapping("/register")
    String register(@RequestParam String name, @RequestParam String email, @RequestParam String password,
                    RedirectAttributes flash) {
        Registration registration = validated(new Registration(name, email, password));
        users.register(registration);
        flash.addFlashAttribute("notice", "Your student account is ready. Sign in to continue.");
        return "redirect:/login";
    }

    @GetMapping("/courses/{id}")
    String course(@PathVariable long id, Model model) {
        Actor viewer = currentActor.optional();
        CourseView course = catalog.course(viewer, id);
        model.addAttribute("course", course);
        model.addAttribute("sessions", schedule.list(viewer, id, null, null));
        model.addAttribute("reviews", learning.reviews(viewer, id));
        boolean manager = viewer != null && (viewer.administrator() || viewer.id() == course.teacher().id());
        boolean active = false;
        if (viewer != null && viewer.role() == Role.STUDENT) {
            try {
                var enrollment = learning.myEnrollment(viewer, id);
                model.addAttribute("progress", learning.myProgress(viewer, id));
                active = enrollment.status() == EnrollmentStatus.ACTIVE;
            } catch (ApiProblem problem) {
                if (problem.status() != HttpStatus.NOT_FOUND) {
                    throw problem;
                }
            }
        }
        model.addAttribute("active", active);
        model.addAttribute("enrollmentOpen", course.status() == CourseStatus.PUBLISHED);
        if (manager || active) {
            model.addAttribute("structure", catalog.structure(viewer, id));
        }
        if (viewer != null && viewer.role() == Role.TEACHER && viewer.id() == course.teacher().id()) {
            model.addAttribute("canGrade", true);
        }
        return "course";
    }

    @PostMapping("/courses/{id}/enroll")
    String enroll(@PathVariable long id, RedirectAttributes flash) {
        learning.enroll(currentActor.required(), id);
        flash.addFlashAttribute("notice", "You are enrolled.");
        return "redirect:/courses/" + id;
    }

    @PostMapping("/courses/{id}/cancel")
    String cancel(@PathVariable long id, RedirectAttributes flash) {
        Actor viewer = currentActor.required();
        learning.cancel(viewer, learning.myEnrollment(viewer, id).id());
        flash.addFlashAttribute("notice", "Enrollment cancelled. Your results are saved.");
        return "redirect:/courses/" + id;
    }

    @GetMapping("/learn/lessons/{id}")
    String lesson(@PathVariable long id, Model model) {
        Actor viewer = currentActor.required();
        LessonView lesson = catalog.lesson(viewer, id);
        model.addAttribute("lesson", lesson);
        model.addAttribute("courseId", catalog.module(viewer, lesson.moduleId()).courseId());
        model.addAttribute("assignments", assignments.lessonAssignments(viewer, id));
        return "lesson";
    }

    @PostMapping("/learn/lessons/{id}/complete")
    String complete(@PathVariable long id, RedirectAttributes flash) {
        learning.completeLesson(currentActor.required(), id);
        flash.addFlashAttribute("notice", "Lesson marked complete.");
        return "redirect:/learn/lessons/" + id;
    }

    @GetMapping("/learn/assignments/{id}")
    String assignment(@PathVariable long id, Model model) {
        Actor viewer = currentActor.required();
        model.addAttribute("assignment", assignments.assignment(viewer, id));
        if (viewer.role() == Role.STUDENT) {
            var own = assignments.mySubmissions(viewer).stream().filter(item -> item.assignmentId() == id)
                    .findFirst().orElse(null);
            model.addAttribute("submission", own);
        }
        return "assignment";
    }

    @PostMapping("/learn/assignments/{id}/submit")
    String submitAssignment(@PathVariable long id, @RequestParam String content, RedirectAttributes flash) {
        assignments.submit(currentActor.required(), id, validated(new SubmissionInput(content)));
        flash.addFlashAttribute("notice", "Solution submitted.");
        return "redirect:/learn/assignments/" + id;
    }

    @GetMapping("/learn/modules/{id}/quiz")
    String quiz(@PathVariable long id, Model model) {
        Actor viewer = currentActor.required();
        model.addAttribute("module", catalog.module(viewer, id));
        try {
            model.addAttribute("quiz", authoring.moduleQuiz(viewer, id));
        } catch (ApiProblem problem) {
            if (problem.status() != HttpStatus.NOT_FOUND) {
                throw problem;
            }
        }
        return "quiz";
    }

    @PostMapping("/learn/quizzes/{id}/start")
    String start(@PathVariable long id) {
        return "redirect:/learn/attempts/" + attempts.start(currentActor.required(), id).attempt().id();
    }

    @GetMapping("/learn/attempts/{id}")
    String attempt(@PathVariable long id, Model model) {
        model.addAttribute("work", attempts.work(currentActor.required(), id));
        return "attempt";
    }

    @PostMapping("/learn/attempts/{id}/submit")
    String submitQuiz(@PathVariable long id, @RequestParam MultiValueMap<String, String> parameters,
                      RedirectAttributes flash) {
        try {
            List<AnswerInput> answers = new ArrayList<>();
            for (var entry : parameters.entrySet()) {
                String key = entry.getKey();
                if (key.startsWith("answer_")) {
                    answers.add(new AnswerInput(Long.valueOf(key.substring("answer_".length())),
                            entry.getValue().stream().map(Long::valueOf).toList()));
                }
            }
            AttemptView result = attempts.submit(currentActor.required(), id, validated(new SubmitInput(answers)));
            flash.addFlashAttribute("notice", result.status() == QuizSubmissionStatus.EXPIRED
                    ? "The deadline passed before the answers were submitted." : "Quiz submitted.");
            return "redirect:/learn/attempts/" + id;
        } catch (NumberFormatException ex) {
            throw ApiProblem.invalid("An answer selection is invalid");
        }
    }

    @GetMapping("/dashboard")
    String dashboard(Model model) {
        Actor viewer = currentActor.required();
        if (viewer.role() == Role.TEACHER) {
            model.addAttribute("courses", catalog.page(viewer, "", null, viewer.id(), null, 0, 100, "title", false).content());
        } else if (viewer.role() == Role.STUDENT) {
            model.addAttribute("enrollments", learning.myEnrollments(viewer));
            model.addAttribute("submissions", assignments.mySubmissions(viewer));
            model.addAttribute("results", attempts.myAttempts(viewer));
        }
        return "dashboard";
    }

    @GetMapping("/teach/courses/{id}/submissions")
    String grading(@PathVariable long id, Model model) {
        Actor viewer = currentActor.required();
        model.addAttribute("course", catalog.course(viewer, id));
        model.addAttribute("submissions", assignments.courseSubmissions(viewer, id));
        return "grading";
    }

    @PostMapping("/teach/courses/{id}/submissions/{submissionId}/grade")
    String grade(@PathVariable long id, @PathVariable long submissionId, @RequestParam Integer score,
                 @RequestParam(defaultValue = "") String feedback, RedirectAttributes flash) {
        Actor viewer = currentActor.required();
        assignments.verifyCourseSubmission(viewer, id, submissionId);
        assignments.grade(viewer, submissionId, validated(new GradeInput(score, feedback)));
        flash.addFlashAttribute("notice", "Grade saved.");
        return "redirect:/teach/courses/" + id + "/submissions";
    }

    private <T> T validated(T input) {
        validator.validate(input).stream().findFirst().ifPresent(violation -> {
            throw ApiProblem.invalid(violation.getPropertyPath() + " " + violation.getMessage());
        });
        return input;
    }
}
