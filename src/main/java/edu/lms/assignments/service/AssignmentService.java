package edu.lms.assignments.service;

import edu.lms.assignments.dto.AssignmentDtos.*;
import edu.lms.assignments.entity.Assignment;
import edu.lms.assignments.entity.Submission;
import edu.lms.assignments.entity.SubmissionStatus;
import edu.lms.assignments.repository.AssignmentRepository;
import edu.lms.assignments.repository.SubmissionRepository;
import edu.lms.catalog.entity.Course;
import edu.lms.catalog.entity.Lesson;
import edu.lms.catalog.repository.LessonRepository;
import edu.lms.catalog.service.CourseAccess;
import edu.lms.common.api.ApiProblem;
import edu.lms.common.security.Actor;
import edu.lms.learning.service.LearningService;
import edu.lms.users.entity.Role;
import edu.lms.users.entity.User;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AssignmentService {
    private final CourseAccess access;
    private final LessonRepository lessons;
    private final AssignmentRepository assignments;
    private final SubmissionRepository submissions;
    private final Clock clock;

    public AssignmentService(CourseAccess access, LessonRepository lessons, AssignmentRepository assignments,
                             SubmissionRepository submissions, Clock clock) {
        this.access = access;
        this.lessons = lessons;
        this.assignments = assignments;
        this.submissions = submissions;
        this.clock = clock;
    }

    public List<AssignmentView> lessonAssignments(Actor actor, long lessonId) {
        access.requireContent(course(requireLesson(lessonId)), actor);
        return assignments.findByLessonIdOrderByDueDateAscIdAsc(lessonId)
                .stream().map(AssignmentService::view).toList();
    }

    public AssignmentView assignment(Actor actor, long id) {
        Assignment assignment = requireAssignment(id);
        access.requireContent(course(assignment.getLesson()), actor);
        return view(assignment);
    }

    @Transactional
    public AssignmentView create(Actor actor, long lessonId, AssignmentInput input) {
        Course course = access.lock(lessons.findCourseId(lessonId).orElseThrow(() -> ApiProblem.missing("Lesson")));
        access.requireTeachingOwner(course, actor);
        access.requireEditable(course);
        Assignment assignment = new Assignment(requireLesson(lessonId));
        apply(assignment, input);
        return view(assignments.save(assignment));
    }

    @Transactional
    public AssignmentView update(Actor actor, long id, AssignmentInput input) {
        Course course = lockAssignmentCourse(id);
        access.requireTeachingOwner(course, actor);
        access.requireEditable(course);
        Assignment assignment = requireAssignment(id);
        if (assignment.getMaxScore() != input.maxScore() && submissions.existsByAssignmentIdAndScoreIsNotNull(id)) {
            throw ApiProblem.conflict("The maximum score is fixed after the first grade");
        }
        apply(assignment, input);
        return view(assignment);
    }

    @Transactional
    public void delete(Actor actor, long id) {
        Course course = lockAssignmentCourse(id);
        access.requireTeachingOwner(course, actor);
        access.requireEditable(course);
        assignments.delete(requireAssignment(id));
    }

    @Transactional
    public SubmissionView submit(Actor actor, long assignmentId, SubmissionInput input) {
        Course course = lockAssignmentCourse(assignmentId);
        User student = access.requireActiveStudent(course, actor, true);
        LearningService.requirePublished(course);
        Assignment assignment = requireAssignment(assignmentId);
        if (submissions.existsByStudentIdAndAssignmentId(actor.id(), assignmentId)) {
            throw ApiProblem.conflict("This assignment already has a submission");
        }
        Instant now = clock.instant();
        if (now.isAfter(assignment.getDueDate())) {
            throw ApiProblem.conflict("The assignment deadline has passed");
        }
        Submission submission = new Submission(assignment, student);
        submission.setContent(input.content());
        submission.setSubmittedAt(now);
        submission.setStatus(SubmissionStatus.SUBMITTED);
        return view(submissions.save(submission));
    }

    @Transactional
    public SubmissionView grade(Actor actor, long id, GradeInput input) {
        Course course = access.lock(submissions.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Submission")));
        access.requireTeachingOwner(course, actor);
        Submission submission = requireSubmission(id);
        if (input.score() < 0 || input.score() > submission.getAssignment().getMaxScore()) {
            throw ApiProblem.invalid("Score must be between 0 and the assignment maximum");
        }
        submission.setScore(input.score());
        submission.setFeedback(input.feedback());
        submission.setStatus(SubmissionStatus.GRADED);
        return view(submission);
    }

    public SubmissionView submission(Actor actor, long id) {
        Submission submission = requireSubmission(id);
        Course course = course(submission.getAssignment().getLesson());
        if (submission.getStudent().getId() != actor.id()
                && !(actor.role() == Role.TEACHER && course.getTeacher().getId() == actor.id())) {
            throw ApiProblem.missing("Submission");
        }
        return view(submission);
    }

    public List<SubmissionView> submissions(Actor actor, long assignmentId) {
        access.requireTeachingOwner(course(requireAssignment(assignmentId).getLesson()), actor);
        return submissions.findByAssignmentIdOrderBySubmittedAtDescIdDesc(assignmentId)
                .stream().map(AssignmentService::view).toList();
    }

    public List<SubmissionView> courseSubmissions(Actor actor, long courseId) {
        access.requireTeachingOwner(access.get(courseId), actor);
        return submissions.findByAssignmentLessonModuleCourseIdOrderBySubmittedAtDescIdDesc(courseId)
                .stream().map(AssignmentService::view).toList();
    }

    public void verifyCourseSubmission(Actor actor, long courseId, long submissionId) {
        access.requireTeachingOwner(access.get(courseId), actor);
        if (!submissions.existsByIdAndAssignmentLessonModuleCourseId(submissionId, courseId)) {
            throw ApiProblem.missing("Submission");
        }
    }

    public List<SubmissionView> mySubmissions(Actor actor) {
        actor.require(Role.STUDENT);
        return submissions.findByStudentIdOrderBySubmittedAtDescIdDesc(actor.id())
                .stream().map(AssignmentService::view).toList();
    }

    private Course lockAssignmentCourse(long id) {
        return access.lock(assignments.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Assignment")));
    }

    private static Course course(Lesson lesson) {
        return lesson.getModule().getCourse();
    }

    private Lesson requireLesson(long id) {
        return lessons.findById(id).orElseThrow(() -> ApiProblem.missing("Lesson"));
    }

    private Assignment requireAssignment(long id) {
        return assignments.findById(id).orElseThrow(() -> ApiProblem.missing("Assignment"));
    }

    private Submission requireSubmission(long id) {
        return submissions.findById(id).orElseThrow(() -> ApiProblem.missing("Submission"));
    }

    private static void apply(Assignment assignment, AssignmentInput input) {
        assignment.setTitle(input.title().strip());
        assignment.setDescription(input.description());
        assignment.setDueDate(input.dueDate());
        assignment.setMaxScore(input.maxScore());
    }

    private static AssignmentView view(Assignment assignment) {
        return new AssignmentView(assignment.getId(), assignment.getLesson().getId(), assignment.getTitle(),
                assignment.getDescription(), assignment.getDueDate(), assignment.getMaxScore());
    }

    private static SubmissionView view(Submission submission) {
        return new SubmissionView(submission.getId(), submission.getAssignment().getId(),
                submission.getStudent().getId(), submission.getStudent().getName(), submission.getSubmittedAt(),
                submission.getContent(), submission.getScore(), submission.getAssignment().getMaxScore(),
                submission.getFeedback(), submission.getStatus());
    }
}
