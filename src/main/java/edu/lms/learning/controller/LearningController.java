package edu.lms.learning.controller;

import edu.lms.common.api.Responses;
import edu.lms.common.security.CurrentActor;
import edu.lms.learning.dto.LearningDtos.*;
import edu.lms.learning.service.LearningService;
import edu.lms.learning.service.ScheduleService;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class LearningController {
    private final LearningService learning;
    private final ScheduleService schedule;
    private final CurrentActor actor;

    public LearningController(LearningService learning, ScheduleService schedule, CurrentActor actor) {
        this.learning = learning;
        this.schedule = schedule;
        this.actor = actor;
    }

    @PostMapping("/courses/{id}/enrollments")
    @ApiResponse(responseCode = "200", description = "Existing record", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "201", description = "New record", useReturnTypeSchema = true)
    public ResponseEntity<EnrollmentView> enroll(@PathVariable long id) {
        EnrollmentChange result = learning.enroll(actor.required(), id);
        return result.created() ? Responses.created("/enrollments/" + result.enrollment().id(), result.enrollment())
                : ResponseEntity.ok(result.enrollment());
    }

    @GetMapping("/courses/{id}/enrollments")
    public List<EnrollmentView> courseEnrollments(@PathVariable long id) {
        return learning.courseEnrollments(actor.required(), id);
    }

    @GetMapping("/enrollments/{id}")
    public EnrollmentView enrollment(@PathVariable long id) {
        return learning.enrollment(actor.required(), id);
    }

    @PostMapping("/enrollments/{id}/cancel")
    public EnrollmentView cancel(@PathVariable long id) {
        return learning.cancel(actor.required(), id);
    }

    @GetMapping({"/me/enrollments", "/me/courses"})
    public List<EnrollmentView> myEnrollments() {
        return learning.myEnrollments(actor.required());
    }

    @GetMapping("/courses/{id}/my-enrollment")
    public EnrollmentView myEnrollment(@PathVariable long id) {
        return learning.myEnrollment(actor.required(), id);
    }

    @PutMapping("/lessons/{id}/completion")
    public Completion completeLesson(@PathVariable long id) {
        return learning.completeLesson(actor.required(), id);
    }

    @GetMapping("/courses/{id}/progress")
    public Progress progress(@PathVariable long id) {
        return learning.myProgress(actor.required(), id);
    }

    @GetMapping("/courses/{id}/reviews")
    public List<ReviewView> reviews(@PathVariable long id) {
        return learning.reviews(actor.optional(), id);
    }

    @GetMapping("/courses/{id}/my-review")
    public ReviewView myReview(@PathVariable long id) {
        return learning.myReview(actor.required(), id);
    }

    @PostMapping("/courses/{id}/my-review")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ReviewView> createReview(@PathVariable long id, @Valid @RequestBody ReviewInput input) {
        return Responses.created("/courses/" + id + "/my-review", learning.createReview(actor.required(), id, input));
    }

    @PutMapping("/courses/{id}/my-review")
    public ReviewView updateReview(@PathVariable long id, @Valid @RequestBody ReviewInput input) {
        return learning.updateReview(actor.required(), id, input);
    }

    @GetMapping("/courses/{courseId}/sessions")
    public List<SessionView> sessions(@PathVariable long courseId,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return schedule.list(actor.optional(), courseId, from, to);
    }

    @GetMapping("/courses/{courseId}/sessions/{id}")
    public SessionView session(@PathVariable long courseId, @PathVariable long id) {
        return schedule.get(actor.optional(), courseId, id);
    }

    @PostMapping("/courses/{courseId}/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<SessionView> createSession(@PathVariable long courseId, @Valid @RequestBody SessionInput input) {
        SessionView session = schedule.create(actor.required(), courseId, input);
        return Responses.created("/courses/" + courseId + "/sessions/" + session.id(), session);
    }

    @PutMapping("/courses/{courseId}/sessions/{id}")
    public SessionView updateSession(@PathVariable long courseId, @PathVariable long id,
                                     @Valid @RequestBody SessionInput input) {
        return schedule.update(actor.required(), courseId, id, input);
    }

    @DeleteMapping("/courses/{courseId}/sessions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> deleteSession(@PathVariable long courseId, @PathVariable long id) {
        schedule.delete(actor.required(), courseId, id);
        return ResponseEntity.noContent().build();
    }
}
