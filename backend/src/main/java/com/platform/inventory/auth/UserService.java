package com.platform.inventory.auth;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.auth.AuthDto.CreateUserRequest;
import com.platform.inventory.auth.AuthDto.RoleResponse;
import com.platform.inventory.auth.AuthDto.UpdateUserRequest;
import com.platform.inventory.auth.AuthDto.UserSummary;
import com.platform.inventory.common.error.ApiException;
import com.platform.inventory.common.error.ConflictException;
import com.platform.inventory.common.error.ResourceNotFoundException;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public UserService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    public List<UserSummary> listUsers() {
        return userRepository.findAllWithRolesOrderByCreatedDesc()
                .stream()
                .map(UserSummary::from)
                .toList();
    }

    public List<RoleResponse> listRoles() {
        return roleRepository.findAllByOrderByNameAsc()
                .stream()
                .map(RoleResponse::from)
                .toList();
    }

    @Transactional
    public UserSummary createUser(CreateUserRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException(
                    "email-already-exists",
                    "Duplicate Email",
                    "A user with email '%s' already exists.".formatted(email)
            );
        }
        Set<Role> roles = resolveRoles(request.roles());
        User user = new User(
                email,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                roles
        );
        UserSummary saved = UserSummary.from(userRepository.save(user));
        // UserSummary never contains passwordHash, so it is safe to store in audit_logs.
        auditService.record("USER_CREATED", "USER", saved.id(), null, saved);
        return saved;
    }

    @Transactional
    public UserSummary updateUser(UUID id, UpdateUserRequest request, AuthPrincipal actor) {
        User user = userRepository.findByIdWithRoles(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        UserSummary before = UserSummary.from(user);

        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName().trim());
        }
        if (request.active() != null) {
            if (!request.active() && actor.userId().equals(user.getId())) {
                throw new ApiException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "cannot-deactivate-self",
                        "Action Not Allowed",
                        "You cannot deactivate your own account."
                );
            }
            user.setActive(request.active());
            if (!request.active()) {
                // Immediately invalidate all refresh tokens for deactivated accounts.
                refreshTokenRepository.revokeAllActiveForUser(user.getId(), Instant.now());
            }
        }
        if (request.roles() != null && !request.roles().isEmpty()) {
            user.setRoles(resolveRoles(request.roles()));
        }

        UserSummary after = UserSummary.from(user);
        auditService.record("USER_UPDATED", "USER", user.getId(), before, after);
        return after;
    }

    @Transactional
    public UserSummary approveRequest(UUID id) {
        User user = userRepository.findByIdWithRoles(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        if (!"PENDING".equals(user.getApprovalStatus()) || user.getRequestedRole() == null) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "no-pending-request",
                    "No Pending Request",
                    "This user does not have a pending role approval request."
            );
        }
        UserSummary before = UserSummary.from(user);
        String targetRole = user.getRequestedRole();
        user.setRoles(resolveRoles(List.of(targetRole)));
        user.setActive(true);
        user.setRequestedRole(null);
        user.setApprovalStatus("APPROVED");

        UserSummary after = UserSummary.from(user);
        auditService.record("ROLE_REQUEST_APPROVED", "USER", user.getId(), before, after);
        return after;
    }

    @Transactional
    public UserSummary rejectRequest(UUID id) {
        User user = userRepository.findByIdWithRoles(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        if (!"PENDING".equals(user.getApprovalStatus())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "no-pending-request",
                    "No Pending Request",
                    "This user does not have a pending role approval request."
            );
        }
        UserSummary before = UserSummary.from(user);
        user.setActive(false);
        user.setApprovalStatus("REJECTED");
        refreshTokenRepository.revokeAllActiveForUser(user.getId(), Instant.now());

        UserSummary after = UserSummary.from(user);
        auditService.record("ROLE_REQUEST_REJECTED", "USER", user.getId(), before, after);
        return after;
    }

    @Transactional
    public void resetPassword(UUID id, String newPassword) {
        User user = userRepository.findByIdWithRoles(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        refreshTokenRepository.revokeAllActiveForUser(user.getId(), Instant.now());
        // Never record the plaintext password in audit_logs.
        auditService.record(
                "ADMIN_PASSWORD_RESET",
                "USER",
                user.getId(),
                null,
                java.util.Map.of("action", "Password reset by admin and active sessions revoked")
        );
    }

    private Set<Role> resolveRoles(List<String> requested) {
        List<String> normalized = requested.stream()
                .map(r -> r.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
        List<Role> found = roleRepository.findByNameIn(normalized);
        if (found.size() != normalized.size()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "invalid-role",
                    "Invalid Role",
                    "One or more requested roles do not exist."
            );
        }
        return new HashSet<>(found);
    }
}
