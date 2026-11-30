package edu.lms.users.dto;

import edu.lms.users.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class UserDtos {
    private UserDtos() {}

    public record Registration(@NotBlank @Size(max = 120) String name,
                               @NotBlank @Email @Size(max = 254) String email,
                               @NotBlank @Size(min = 8, max = 72) String password) {}

    public record CreateUser(@NotBlank @Size(max = 120) String name,
                             @NotBlank @Email @Size(max = 254) String email,
                             @NotBlank @Size(min = 8, max = 72) String password,
                             @NotNull Role role) {}

    public record UpdateUser(@NotBlank @Size(max = 120) String name,
                             @NotBlank @Email @Size(max = 254) String email,
                             @NotNull Role role, @NotNull Boolean active) {}

    public record UserView(long id, String name, String email, Role role, boolean active) {}

    public record ProfileInput(@Size(max = 3000) String bio, @Size(max = 500) String avatarUrl) {}

    public record ProfileView(long id, long userId, String bio, String avatarUrl) {}
}
