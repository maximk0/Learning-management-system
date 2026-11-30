package edu.lms.quizzes.controller;

import edu.lms.common.api.ApiProblem;
import edu.lms.common.api.Responses;
import edu.lms.common.security.CurrentActor;
import edu.lms.quizzes.dto.QuizDtos.*;
import edu.lms.quizzes.entity.QuizSubmissionStatus;
import edu.lms.quizzes.service.QuizAttemptService;
import edu.lms.quizzes.service.QuizAuthoringService;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class QuizController {
    private final QuizAuthoringService authoring;
    private final QuizAttemptService attempts;
    private final CurrentActor actor;

    public QuizController(QuizAuthoringService authoring, QuizAttemptService attempts, CurrentActor actor) {
        this.authoring = authoring;
        this.attempts = attempts;
        this.actor = actor;
    }

    @GetMapping("/modules/{id}/quiz")
    public QuizView moduleQuiz(@PathVariable long id) {
        return authoring.moduleQuiz(actor.required(), id);
    }

    @PostMapping("/modules/{id}/quiz")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<QuizView> create(@PathVariable long id, @Valid @RequestBody QuizInput input) {
        QuizView quiz = authoring.create(actor.required(), id, input);
        return Responses.created("/quizzes/" + quiz.id(), quiz);
    }

    @GetMapping("/quizzes/{id}")
    public QuizView quiz(@PathVariable long id) {
        return authoring.quiz(actor.required(), id);
    }

    @GetMapping("/quizzes/{id}/play")
    public StudentQuiz play(@PathVariable long id) {
        return attempts.studentQuiz(actor.required(), id);
    }

    @PutMapping("/quizzes/{id}")
    public QuizView update(@PathVariable long id, @Valid @RequestBody QuizInput input) {
        return authoring.update(actor.required(), id, input);
    }

    @DeleteMapping("/quizzes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> delete(@PathVariable long id) {
        authoring.delete(actor.required(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/quizzes/{id}/publish")
    public QuizView publish(@PathVariable long id) {
        return authoring.publish(actor.required(), id);
    }

    @PostMapping("/quizzes/{id}/unpublish")
    public QuizView unpublish(@PathVariable long id) {
        return authoring.unpublish(actor.required(), id);
    }

    @GetMapping("/quizzes/{id}/questions")
    public List<EditorQuestion> questions(@PathVariable long id) {
        return authoring.questions(actor.required(), id);
    }

    @PostMapping("/quizzes/{id}/questions")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<EditorQuestion> createQuestion(@PathVariable long id, @Valid @RequestBody QuestionInput input) {
        EditorQuestion question = authoring.createQuestion(actor.required(), id, input);
        return Responses.created("/questions/" + question.id(), question);
    }

    @GetMapping("/questions/{id}")
    public EditorQuestion question(@PathVariable long id) {
        return authoring.question(actor.required(), id);
    }

    @PutMapping("/questions/{id}")
    public EditorQuestion updateQuestion(@PathVariable long id, @Valid @RequestBody QuestionInput input) {
        return authoring.updateQuestion(actor.required(), id, input);
    }

    @DeleteMapping("/questions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> deleteQuestion(@PathVariable long id) {
        authoring.deleteQuestion(actor.required(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/questions/{id}/options")
    public List<EditorOption> options(@PathVariable long id) {
        return authoring.question(actor.required(), id).options();
    }

    @PostMapping("/questions/{id}/options")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<EditorOption> createOption(@PathVariable long id, @Valid @RequestBody OptionInput input) {
        EditorOption option = authoring.createOption(actor.required(), id, input);
        return Responses.created("/options/" + option.id(), option);
    }

    @GetMapping("/options/{id}")
    public EditorOption option(@PathVariable long id) {
        return authoring.option(actor.required(), id);
    }

    @PutMapping("/options/{id}")
    public EditorOption updateOption(@PathVariable long id, @Valid @RequestBody OptionInput input) {
        return authoring.updateOption(actor.required(), id, input);
    }

    @DeleteMapping("/options/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> deleteOption(@PathVariable long id) {
        authoring.deleteOption(actor.required(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/quizzes/{id}/attempts")
    @ApiResponse(responseCode = "200", description = "Existing record", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "201", description = "New record", useReturnTypeSchema = true)
    public ResponseEntity<AttemptView> start(@PathVariable long id) {
        AttemptStart result = attempts.start(actor.required(), id);
        return result.created() ? Responses.created("/quiz-submissions/" + result.attempt().id(), result.attempt())
                : ResponseEntity.ok(result.attempt());
    }

    @GetMapping("/quizzes/{id}/attempts")
    public List<AttemptView> attempts(@PathVariable long id) {
        return attempts.quizAttempts(actor.required(), id);
    }

    @GetMapping("/quiz-submissions/{id}")
    public AttemptView result(@PathVariable long id) {
        return attempts.attempt(actor.required(), id);
    }

    @PostMapping("/quiz-submissions/{id}/submit")
    public AttemptView submit(@PathVariable long id, @Valid @RequestBody SubmitInput input) {
        AttemptView result = attempts.submit(actor.required(), id, input);
        if (result.status() == QuizSubmissionStatus.EXPIRED) {
            throw ApiProblem.conflict("The attempt deadline has passed");
        }
        return result;
    }

    @GetMapping("/me/quiz-submissions")
    public List<AttemptView> myResults() {
        return attempts.myAttempts(actor.required());
    }
}
