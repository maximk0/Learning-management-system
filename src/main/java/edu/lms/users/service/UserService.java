package edu.lms.users.service;

import edu.lms.catalog.repository.CourseRepository;
import edu.lms.common.api.ApiProblem;
import edu.lms.common.security.Actor;
import edu.lms.users.dto.UserDtos.*;
import edu.lms.users.entity.Profile;
import edu.lms.users.entity.Role;
import edu.lms.users.entity.User;
import edu.lms.users.repository.ProfileRepository;
import edu.lms.users.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {
    private final UserRepository users;
    private final ProfileRepository profiles;
    private final CourseRepository courses;
    private final PasswordEncoder passwords;

    public UserService(UserRepository users, ProfileRepository profiles, CourseRepository courses,
                       PasswordEncoder passwords) {
        this.users = users;
        this.profiles = profiles;
        this.courses = courses;
        this.passwords = passwords;
    }

    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public UserView register(Registration input) {
        return create(input.name(), input.email(), input.password(), Role.STUDENT);
    }

    @Transactional
    public UserView create(Actor actor, CreateUser input) {
        actor.require(Role.ADMIN);
        return create(input.name(), input.email(), input.password(), input.role());
    }

    private UserView create(String name, String email, String password, Role role) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiProblem.invalid("Password must fit in 72 UTF-8 bytes");
        }
        String normalized = normalizeEmail(email);
        if (users.existsByEmail(normalized)) {
            throw ApiProblem.conflict("Email is already registered");
        }
        User user = new User();
        user.setName(name.strip());
        user.setEmail(normalized);
        user.setPasswordHash(passwords.encode(password));
        user.setRole(role);
        user.setActive(true);
        return view(users.save(user));
    }

    public List<UserView> list(Actor actor) {
        actor.require(Role.ADMIN);
        return users.findAllByOrderById().stream().map(UserService::view).toList();
    }

    public UserView get(Actor actor, long id) {
        actor.requireSelfOrAdministrator(id);
        return view(requireUser(id));
    }

    @Transactional
    public UserView update(Actor actor, long id, UpdateUser input) {
        actor.requireSelfOrAdministrator(id);
        User user = lockUser(id);
        if (!actor.administrator() && (input.role() != user.getRole() || input.active() != user.isActive())) {
            throw ApiProblem.forbidden();
        }
        if (user.getRole() != input.role()) {
            throw ApiProblem.conflict("An existing account keeps its assigned role");
        }
        if (id == actor.id() && !input.active()) {
            throw ApiProblem.conflict("You cannot deactivate your own account");
        }
        if (user.getRole() == Role.TEACHER && !input.active() && courses.existsByTeacherId(id)) {
            throw ApiProblem.conflict("Reassign the teacher's courses before deactivating the account");
        }
        user.setName(input.name().strip());
        user.setEmail(normalizeEmail(input.email()));
        user.setActive(input.active());
        return view(user);
    }

    @Transactional
    public void delete(Actor actor, long id) {
        actor.require(Role.ADMIN);
        if (actor.id() == id) {
            throw ApiProblem.conflict("You cannot delete your own account");
        }
        User user = lockUser(id);
        profiles.findByUserId(id).ifPresent(profiles::delete);
        users.delete(user);
    }

    public ProfileView profile(Actor actor, long id) {
        actor.requireSelfOrAdministrator(id);
        return profiles.findByUserId(id).map(UserService::view)
                .orElseThrow(() -> ApiProblem.missing("Profile"));
    }

    @Transactional
    public ProfileView createProfile(Actor actor, long id, ProfileInput input) {
        actor.requireSelfOrAdministrator(id);
        User user = lockUser(id);
        if (profiles.findByUserId(id).isPresent()) {
            throw ApiProblem.conflict("The user already has a profile");
        }
        return saveProfile(new Profile(user), input);
    }

    @Transactional
    public ProfileView setProfile(Actor actor, long id, ProfileInput input) {
        actor.requireSelfOrAdministrator(id);
        lockUser(id);
        Profile profile = profiles.findByUserId(id).orElseThrow(() -> ApiProblem.missing("Profile"));
        return saveProfile(profile, input);
    }

    private ProfileView saveProfile(Profile profile, ProfileInput input) {
        profile.setBio(input.bio());
        profile.setAvatarUrl(input.avatarUrl());
        return view(profiles.save(profile));
    }

    @Transactional
    public void deleteProfile(Actor actor, long id) {
        actor.requireSelfOrAdministrator(id);
        lockUser(id);
        profiles.delete(profiles.findByUserId(id).orElseThrow(() -> ApiProblem.missing("Profile")));
    }

    private User requireUser(long id) {
        return users.findById(id).orElseThrow(() -> ApiProblem.missing("User"));
    }

    private User lockUser(long id) {
        return users.lockById(id).orElseThrow(() -> ApiProblem.missing("User"));
    }

    private static UserView view(User user) {
        return new UserView(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.isActive());
    }

    private static ProfileView view(Profile profile) {
        return new ProfileView(profile.getId(), profile.getUser().getId(), profile.getBio(), profile.getAvatarUrl());
    }
}
