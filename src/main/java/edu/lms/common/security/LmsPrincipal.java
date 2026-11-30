package edu.lms.common.security;

import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

public final class LmsPrincipal extends User {
    private final long id;

    public LmsPrincipal(edu.lms.users.entity.User user) {
        super(user.getEmail(), user.getPasswordHash(), user.isActive(), true, true, true,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        this.id = user.getId();
    }

    public long id() {
        return id;
    }
}
