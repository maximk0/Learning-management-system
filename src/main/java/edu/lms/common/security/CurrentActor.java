package edu.lms.common.security;

import edu.lms.common.api.ApiProblem;
import edu.lms.users.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentActor {
    private final UserRepository users;

    public CurrentActor(UserRepository users) {
        this.users = users;
    }

    public Actor optional() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LmsPrincipal principal)) {
            return null;
        }
        return users.findById(principal.id())
                .filter(user -> user.isActive())
                .map(user -> new Actor(user.getId(), user.getRole()))
                .orElse(null);
    }

    public Actor required() {
        Actor actor = optional();
        if (actor == null) {
            throw ApiProblem.unauthenticated();
        }
        return actor;
    }
}
