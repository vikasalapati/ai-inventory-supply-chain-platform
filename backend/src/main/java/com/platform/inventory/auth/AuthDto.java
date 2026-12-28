package com.platform.inventory.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AuthDto {

    private AuthDto() {
    }

    public record LoginRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email,

            @NotBlank(message = "Password is required")
            String password
    ) {
    }

    public record UserSummary(
            UUID id,
            String email,
            String fullName,
            boolean active,
            List<String> roles,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static UserSummary from(User user) {
            List<String> roleNames = user.getRoles().stream()
                    .map(Role::getName)
                    .sorted()
                    .toList();
            return new UserSummary(
                    user.getId(),
                    user.getEmail(),
                    user.getFullName(),
                    user.isActive(),
                    roleNames,
                    user.getCreatedAt(),
                    user.getUpdatedAt()
            );
        }
    }

    public record AuthTokenResponse(
            String accessToken,
            long expiresInSeconds,
            UserSummary user
    ) {
    }

    public record RoleResponse(
            UUID id,
            String name,
            String description
    ) {
        public static RoleResponse from(Role role) {
            return new RoleResponse(role.getId(), role.getName(), role.getDescription());
        }
    }

    public record CreateUserRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            @Size(max = 160)
            String email,

            @NotBlank(message = "Full name is required")
            @Size(max = 160)
            String fullName,

            @NotBlank(message = "Password is required")
            @Size(min = 10, max = 100, message = "Password must be at least 10 characters")
            String password,

            @NotEmpty(message = "Assign at least one role")
            List<String> roles
    ) {
    }

    public record UpdateUserRequest(
            @Size(max = 160)
            String fullName,
            Boolean active,
            List<String> roles
    ) {
    }
}
