package edu.lms.catalog.service;

import edu.lms.catalog.entity.Course;
import edu.lms.catalog.entity.CourseStatus;
import edu.lms.catalog.repository.CourseRepository;
import edu.lms.common.api.ApiProblem;
import edu.lms.common.security.Actor;
import edu.lms.learning.entity.EnrollmentStatus;
import edu.lms.learning.repository.EnrollmentRepository;
import edu.lms.users.entity.Role;
import edu.lms.users.entity.User;
import edu.lms.users.repository.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(propagation = Propagation.MANDATORY)
public class CourseAccess {
    private final CourseRepository courses;
    private final EnrollmentRepository enrollments;
    private final UserRepository users;

    public CourseAccess(CourseRepository courses, EnrollmentRepository enrollments, UserRepository users) {
        this.courses = courses;
        this.enrollments = enrollments;
        this.users = users;
    }

    public Course get(long id) {
        return courses.findById(id).orElseThrow(() -> ApiProblem.missing("Course"));
    }

    public Course lock(long id) {
        return courses.lockById(id).orElseThrow(() -> ApiProblem.missing("Course"));
    }

    public void requireVisible(Course course, Actor actor) {
        if (course.getStatus() == CourseStatus.DRAFT && !manages(course, actor)) {
            throw ApiProblem.missing("Course");
        }
    }

    public boolean manages(Course course, Actor actor) {
        return actor != null && (actor.administrator()
                || (actor.role() == Role.TEACHER && actor.id() == course.getTeacher().getId()));
    }

    public void requireManager(Course course, Actor actor) {
        if (!manages(course, actor)) {
            throw ApiProblem.forbidden();
        }
    }

    public void requireTeachingOwner(Course course, Actor actor) {
        actor.require(Role.TEACHER);
        if (actor.id() != course.getTeacher().getId()) {
            throw ApiProblem.forbidden();
        }
    }

    public void requireContent(Course course, Actor actor) {
        if (!manages(course, actor) && (actor == null || actor.role() != Role.STUDENT
                || !activeEnrollment(actor.id(), course.getId()))) {
            throw ApiProblem.forbidden();
        }
    }

    public boolean activeEnrollment(long studentId, long courseId) {
        return enrollments.existsByStudentIdAndCourseIdAndStatus(studentId, courseId, EnrollmentStatus.ACTIVE);
    }

    public User requireActiveStudent(Course course, Actor actor, boolean requireEnrollment) {
        actor.require(Role.STUDENT);
        User student = users.lockById(actor.id()).filter(user -> user.isActive() && user.getRole() == Role.STUDENT)
                .orElseThrow(ApiProblem::forbidden);
        if (requireEnrollment && !activeEnrollment(actor.id(), course.getId())) {
            throw ApiProblem.forbidden();
        }
        return student;
    }

    public void requireEditable(Course course) {
        if (course.getStatus() == CourseStatus.ARCHIVED) {
            throw ApiProblem.conflict("Archived courses cannot be edited");
        }
    }
}
