package edu.lms.common.security;

import edu.lms.common.api.ApiProblem;
import edu.lms.users.entity.Role;

public record Actor(long id, Role role) {
    public boolean administrator() {
        return role == Role.ADMIN;
    }

    public Actor require(Role required) {
        if (role != required) {
            throw ApiProblem.forbidden();
        }
        return this;
    }

    public void requireSelfOrAdministrator(long userId) {
        if (id != userId && !administrator()) {
            throw ApiProblem.forbidden();
        }
    }
}
