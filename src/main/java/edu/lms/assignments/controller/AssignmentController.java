package edu.lms.assignments.controller;

import edu.lms.assignments.dto.AssignmentDtos.*;
import edu.lms.assignments.service.AssignmentService;
import edu.lms.common.api.Responses;
import edu.lms.common.security.CurrentActor;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AssignmentController {
    private final AssignmentService assignments;
    private final CurrentActor actor;

    public AssignmentController(AssignmentService assignments, CurrentActor actor) {
        this.assignments = assignments;
        this.actor = actor;
    }

    @GetMapping("/lessons/{id}/assignments")
    public List<AssignmentView> lessonAssignments(@PathVariable long id) {
        return assignments.lessonAssignments(actor.required(), id);
    }

    @PostMapping("/lessons/{id}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<AssignmentView> create(@PathVariable long id, @Valid @RequestBody AssignmentInput input) {
        AssignmentView view = assignments.create(actor.required(), id, input);
        return Responses.created("/assignments/" + view.id(), view);
    }

    @GetMapping("/assignments/{id}")
    public AssignmentView assignment(@PathVariable long id) {
        return assignments.assignment(actor.required(), id);
    }

    @PutMapping("/assignments/{id}")
    public AssignmentView update(@PathVariable long id, @Valid @RequestBody AssignmentInput input) {
        return assignments.update(actor.required(), id, input);
    }

    @DeleteMapping("/assignments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> delete(@PathVariable long id) {
        assignments.delete(actor.required(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/assignments/{id}/submissions")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<SubmissionView> submit(@PathVariable long id, @Valid @RequestBody SubmissionInput input) {
        SubmissionView view = assignments.submit(actor.required(), id, input);
        return Responses.created("/submissions/" + view.id(), view);
    }

    @GetMapping("/assignments/{id}/submissions")
    public List<SubmissionView> submissions(@PathVariable long id) {
        return assignments.submissions(actor.required(), id);
    }

    @GetMapping("/courses/{id}/submissions")
    public List<SubmissionView> courseSubmissions(@PathVariable long id) {
        return assignments.courseSubmissions(actor.required(), id);
    }

    @GetMapping("/me/submissions")
    public List<SubmissionView> mySubmissions() {
        return assignments.mySubmissions(actor.required());
    }

    @GetMapping("/submissions/{id}")
    public SubmissionView submission(@PathVariable long id) {
        return assignments.submission(actor.required(), id);
    }

    @PutMapping("/submissions/{id}/grade")
    public SubmissionView grade(@PathVariable long id, @Valid @RequestBody GradeInput input) {
        return assignments.grade(actor.required(), id, input);
    }
}
