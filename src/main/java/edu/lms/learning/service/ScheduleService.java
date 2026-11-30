package edu.lms.learning.service;

import edu.lms.catalog.entity.Course;
import edu.lms.catalog.service.CourseAccess;
import edu.lms.common.api.ApiProblem;
import edu.lms.common.security.Actor;
import edu.lms.learning.dto.LearningDtos.SessionInput;
import edu.lms.learning.dto.LearningDtos.SessionView;
import edu.lms.learning.entity.CourseSession;
import edu.lms.learning.repository.CourseSessionRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ScheduleService {
    private final CourseAccess access;
    private final CourseSessionRepository sessions;

    public ScheduleService(CourseAccess access, CourseSessionRepository sessions) {
        this.access = access;
        this.sessions = sessions;
    }

    public List<SessionView> list(Actor actor, long courseId, Instant from, Instant to) {
        access.requireVisible(access.get(courseId), actor);
        if (from != null && to != null && !from.isBefore(to)) {
            throw ApiProblem.invalid("The start of the period must precede the end");
        }
        return sessions.findInPeriod(courseId, from, to).stream().map(ScheduleService::view).toList();
    }

    public SessionView get(Actor actor, long courseId, long id) {
        access.requireVisible(access.get(courseId), actor);
        return view(requireSession(courseId, id));
    }

    @Transactional
    public SessionView create(Actor actor, long courseId, SessionInput input) {
        Course course = writable(actor, courseId);
        validate(courseId, 0, input);
        CourseSession session = new CourseSession(course);
        apply(session, input);
        return view(sessions.save(session));
    }

    @Transactional
    public SessionView update(Actor actor, long courseId, long id, SessionInput input) {
        writable(actor, courseId);
        CourseSession session = requireSession(courseId, id);
        validate(courseId, id, input);
        apply(session, input);
        return view(session);
    }

    @Transactional
    public void delete(Actor actor, long courseId, long id) {
        writable(actor, courseId);
        sessions.delete(requireSession(courseId, id));
    }

    private Course writable(Actor actor, long courseId) {
        Course course = access.lock(courseId);
        access.requireManager(course, actor);
        access.requireEditable(course);
        return course;
    }

    private CourseSession requireSession(long courseId, long id) {
        return sessions.findById(id).filter(session -> session.getCourse().getId() == courseId)
                .orElseThrow(() -> ApiProblem.missing("Session"));
    }

    private void validate(long courseId, long id, SessionInput input) {
        if (!input.startsAt().isBefore(input.endsAt())) {
            throw ApiProblem.invalid("The session must start before it ends");
        }
        if (empty(input.location()) && empty(input.meetingUrl())) {
            throw ApiProblem.invalid("Enter a location or meeting URL");
        }
        if (sessions.existsByCourseIdAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
                courseId, input.endsAt(), input.startsAt(), id)) {
            throw ApiProblem.conflict("The session overlaps another session in this course");
        }
    }

    private static boolean empty(String value) {
        return value == null || value.isBlank();
    }

    private static void apply(CourseSession session, SessionInput input) {
        session.setTitle(input.title().strip());
        session.setStartsAt(input.startsAt());
        session.setEndsAt(input.endsAt());
        session.setLocation(empty(input.location()) ? null : input.location());
        session.setMeetingUrl(empty(input.meetingUrl()) ? null : input.meetingUrl());
    }

    private static SessionView view(CourseSession session) {
        return new SessionView(session.getId(), session.getCourse().getId(), session.getTitle(), session.getStartsAt(),
                session.getEndsAt(), session.getLocation(), session.getMeetingUrl());
    }
}
