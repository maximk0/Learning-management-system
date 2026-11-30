package edu.lms.users.controller;

import edu.lms.common.api.Responses;
import edu.lms.common.security.CurrentActor;
import edu.lms.users.dto.UserDtos.*;
import edu.lms.users.service.UserService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class UserController {
    private final UserService users;
    private final CurrentActor actor;

    public UserController(UserService users, CurrentActor actor) {
        this.users = users;
        this.actor = actor;
    }

    @GetMapping("/csrf")
    public Token csrf(CsrfToken token) {
        return new Token(token.getHeaderName(), token.getParameterName(), token.getToken());
    }

    @PostMapping("/users/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<UserView> register(@Valid @RequestBody Registration input) {
        UserView user = users.register(input);
        return Responses.created("/users/" + user.id(), user);
    }

    @GetMapping("/users")
    public List<UserView> list() {
        return users.list(actor.required());
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<UserView> create(@Valid @RequestBody CreateUser input) {
        UserView user = users.create(actor.required(), input);
        return Responses.created("/users/" + user.id(), user);
    }

    @GetMapping("/users/{id}")
    public UserView get(@PathVariable long id) {
        return users.get(actor.required(), id);
    }

    @PutMapping("/users/{id}")
    public UserView update(@PathVariable long id, @Valid @RequestBody UpdateUser input) {
        return users.update(actor.required(), id, input);
    }

    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> delete(@PathVariable long id) {
        users.delete(actor.required(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users/{id}/profile")
    public ProfileView profile(@PathVariable long id) {
        return users.profile(actor.required(), id);
    }

    @PostMapping("/users/{id}/profile")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ProfileView> createProfile(@PathVariable long id, @Valid @RequestBody ProfileInput input) {
        return Responses.created("/users/" + id + "/profile", users.createProfile(actor.required(), id, input));
    }

    @PutMapping("/users/{id}/profile")
    public ProfileView updateProfile(@PathVariable long id, @Valid @RequestBody ProfileInput input) {
        return users.setProfile(actor.required(), id, input);
    }

    @DeleteMapping("/users/{id}/profile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> deleteProfile(@PathVariable long id) {
        users.deleteProfile(actor.required(), id);
        return ResponseEntity.noContent().build();
    }

    public record Token(String headerName, String parameterName, String token) {}
}
