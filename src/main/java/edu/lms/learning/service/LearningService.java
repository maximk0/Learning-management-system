package edu.lms.learning.service;

import edu.lms.catalog.entity.Course;
import edu.lms.catalog.entity.CourseStatus;
import edu.lms.catalog.entity.Lesson;
import edu.lms.catalog.repository.LessonRepository;
import edu.lms.catalog.service.CourseAccess;
import edu.lms.common.api.ApiProblem;
import edu.lms.common.security.Actor;
import edu.lms.learning.dto.LearningDtos.*;
import edu.lms.learning.entity.*;
import edu.lms.learning.repository.CourseReviewRepository;
import edu.lms.learning.repository.EnrollmentRepository;
import edu.lms.learning.repository.LessonProgressRepository;
import edu.lms.users.entity.Role;
import edu.lms.users.entity.User;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class LearningService {
    private final CourseAccess access;
    private final EnrollmentRepository enrollments;
    private final LessonRepository lessons;
    private final LessonProgressRepository progress;
    private final CourseReviewRepository reviews;
    private final Clock clock;

    public LearningService(CourseAccess access, EnrollmentRepository enrollments, LessonRepository lessons,
                           LessonProgressRepository progress, CourseReviewRepository reviews, Clock clock) {
        this.access = access;
        this.enrollments = enrollments;
        this.lessons = lessons;
        this.progress = progress;
        this.reviews = reviews;
        this.clock = clock;
    }

    @Transactional
    public EnrollmentChange enroll(Actor actor, long courseId) {
        Course course = access.lock(courseId);
        User student = access.requireActiveStudent(course, actor, false);
        Enrollment existing = enrollments.findByStudentIdAndCourseId(actor.id(), courseId).orElse(null);
        if (existing != null && existing.getStatus() == EnrollmentStatus.ACTIVE) {
            return new EnrollmentChange(view(existing), false);
        }
        requirePublished(course);
        if (existing != null) {
            existing.setStatus(EnrollmentStatus.ACTIVE);
            return new EnrollmentChange(view(existing), false);
        }
        Enrollment enrollment = new Enrollment(student, course);
        enrollment.setStatus(EnrollmentStatus.ACTIVE);
        enrollment.setEnrollDate(clock.instant());
        return new EnrollmentChange(view(enrollments.save(enrollment)), true);
    }

    @Transactional
    public EnrollmentView cancel(Actor actor, long id) {
        long courseId = enrollments.findCourseId(id).orElseThrow(() -> ApiProblem.missing("Enrollment"));
        access.lock(courseId);
        Enrollment enrollment = ownEnrollment(actor, id);
        enrollment.setStatus(EnrollmentStatus.CANCELLED);
        return view(enrollment);
    }

    public EnrollmentView enrollment(Actor actor, long id) {
        Enrollment enrollment = enrollments.findById(id).orElseThrow(() -> ApiProblem.missing("Enrollment"));
        if (enrollment.getStudent().getId() != actor.id() && !access.manages(enrollment.getCourse(), actor)) {
            throw ApiProblem.missing("Enrollment");
        }
        return view(enrollment);
    }

    public List<EnrollmentView> courseEnrollments(Actor actor, long courseId) {
        access.requireManager(access.get(courseId), actor);
        return enrollments.findByCourseIdAndStatusOrderById(courseId, EnrollmentStatus.ACTIVE)
                .stream().map(LearningService::view).toList();
    }

    public List<EnrollmentView> myEnrollments(Actor actor) {
        actor.require(Role.STUDENT);
        return enrollments.findByStudentIdAndStatusOrderById(actor.id(), EnrollmentStatus.ACTIVE)
                .stream().map(LearningService::view).toList();
    }

    public EnrollmentView myEnrollment(Actor actor, long courseId) {
        actor.require(Role.STUDENT);
        access.requireVisible(access.get(courseId), actor);
        return enrollments.findByStudentIdAndCourseId(actor.id(), courseId).map(LearningService::view)
                .orElseThrow(() -> ApiProblem.missing("Enrollment"));
    }

    @Transactional
    public Completion completeLesson(Actor actor, long lessonId) {
        long courseId = lessons.findCourseId(lessonId).orElseThrow(() -> ApiProblem.missing("Lesson"));
        Course course = access.lock(courseId);
        User student = access.requireActiveStudent(course, actor, true);
        return progress.findByStudentIdAndLessonId(actor.id(), lessonId).map(LearningService::view)
                .orElseGet(() -> {
                    requirePublished(course);
                    Lesson lesson = lessons.findById(lessonId).orElseThrow(() -> ApiProblem.missing("Lesson"));
                    LessonProgress completion = new LessonProgress(student, lesson);
                    completion.setCompletedAt(clock.instant());
                    return view(progress.save(completion));
                });
    }

    public Progress myProgress(Actor actor, long courseId) {
        myEnrollment(actor, courseId);
        return calculateProgress(actor.id(), courseId);
    }

    public List<ReviewView> reviews(Actor actor, long courseId) {
        access.requireVisible(access.get(courseId), actor);
        return reviews.findByCourseIdOrderByCreatedAtDescIdDesc(courseId)
                .stream().map(LearningService::view).toList();
    }

    public ReviewView myReview(Actor actor, long courseId) {
        actor.require(Role.STUDENT);
        return view(requireReview(actor.id(), courseId));
    }

    @Transactional
    public ReviewView createReview(Actor actor, long courseId, ReviewInput input) {
        Course course = access.lock(courseId);
        User student = access.requireActiveStudent(course, actor, true);
        if (reviews.findByStudentIdAndCourseId(actor.id(), courseId).isPresent()) {
            throw ApiProblem.conflict("A review already exists for this course");
        }
        if (!calculateProgress(actor.id(), courseId).completed()) {
            throw ApiProblem.conflict("Complete all lessons before reviewing the course");
        }
        CourseReview review = new CourseReview(course, student);
        review.setCreatedAt(clock.instant());
        apply(review, input);
        return view(reviews.save(review));
    }

    @Transactional
    public ReviewView updateReview(Actor actor, long courseId, ReviewInput input) {
        Course course = access.lock(courseId);
        access.requireActiveStudent(course, actor, false);
        CourseReview review = requireReview(actor.id(), courseId);
        apply(review, input);
        return view(review);
    }

    private CourseReview requireReview(long studentId, long courseId) {
        return reviews.findByStudentIdAndCourseId(studentId, courseId)
                .orElseThrow(() -> ApiProblem.missing("Review"));
    }

    private Progress calculateProgress(long studentId, long courseId) {
        long total = lessons.countByModuleCourseId(courseId);
        long completed = progress.countByStudentIdAndLessonModuleCourseId(studentId, courseId);
        return new Progress(completed, total, total > 0 && completed == total);
    }

    private Enrollment ownEnrollment(Actor actor, long id) {
        actor.require(Role.STUDENT);
        return enrollments.findById(id).filter(enrollment -> enrollment.getStudent().getId() == actor.id())
                .orElseThrow(() -> ApiProblem.missing("Enrollment"));
    }

    public static void requirePublished(Course course) {
        if (course.getStatus() != CourseStatus.PUBLISHED) {
            throw ApiProblem.conflict("The course is not open for new learning activity");
        }
    }

    private static void apply(CourseReview review, ReviewInput input) {
        review.setRating(input.rating());
        review.setComment(input.comment());
    }

    private static EnrollmentView view(Enrollment enrollment) {
        return new EnrollmentView(enrollment.getId(), enrollment.getStudent().getId(),
                enrollment.getStudent().getName(), enrollment.getCourse().getId(),
                enrollment.getCourse().getTitle(), enrollment.getEnrollDate(), enrollment.getStatus());
    }

    private static Completion view(LessonProgress completion) {
        return new Completion(completion.getId(), completion.getLesson().getId(), completion.getCompletedAt());
    }

    private static ReviewView view(CourseReview review) {
        return new ReviewView(review.getId(), review.getCourse().getId(), review.getStudent().getId(),
                review.getStudent().getName(), review.getRating(), review.getComment(), review.getCreatedAt());
    }
}
