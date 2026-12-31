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

    public record AuthConfigResponse(
            boolean selfSignupEnabled,
            boolean emailResetEnabled
    ) {
    }

    /**
     * Public self-registration request.
     * SECURITY RULE: Elevated requested roles NEVER auto-activate.
     * Only ANALYST activates immediately; ADMIN, WAREHOUSE_MANAGER, and PROCUREMENT
     * create an inactive PENDING account awaiting existing ADMIN approval.
     */
    public record RegisterRequest(
            @NotBlank(message = "Full name is required")
            @Size(max = 160, message = "Full name must be at most 160 characters")
            String fullName,

            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            @Size(max = 160, message = "Email must be at most 160 characters")
            String email,

            @NotBlank(message = "Password is required")
            @Size(min = 10, max = 100, message = "Password must be at least 10 characters")
            String password,

            @Size(max = 40)
            String requestedRole
    ) {
    }

    public record RegisterResponse(
            boolean pendingApproval,
            String message,
            String accessToken,
            long expiresInSeconds,
            UserSummary user
    ) {
    }

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email
    ) {
    }

    public record ForgotPasswordResponse(
            String message,
            boolean emailDeliveryConfigured
    ) {
    }

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset token is required")
            String token,

            @NotBlank(message = "New password is required")
            @Size(min = 10, max = 100, message = "New password must be at least 10 characters")
            String newPassword
    ) {
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is required")
            String currentPassword,

            @NotBlank(message = "New password is required")
            @Size(min = 10, max = 100, message = "New password must be at least 10 characters")
            String newPassword
    ) {
    }

    public record AdminResetPasswordRequest(
            @NotBlank(message = "New password is required")
            @Size(min = 10, max = 100, message = "New password must be at least 10 characters")
            String newPassword
    ) {
    }

    public record UserSummary(
            UUID id,
            String email,
            String fullName,
            boolean active,
            List<String> roles,
            String requestedRole,
            String approvalStatus,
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
                    user.getRequestedRole(),
                    user.getApprovalStatus(),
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
