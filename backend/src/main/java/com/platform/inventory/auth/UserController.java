package com.platform.inventory.auth;

import com.platform.inventory.auth.AuthDto.AdminResetPasswordRequest;
import com.platform.inventory.auth.AuthDto.CreateUserRequest;
import com.platform.inventory.auth.AuthDto.RoleResponse;
import com.platform.inventory.auth.AuthDto.UpdateUserRequest;
import com.platform.inventory.auth.AuthDto.UserSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/users")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Users & Roles", description = "User administration and RBAC assignment (ADMIN only)")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "List all users and their assigned roles")
    public List<UserSummary> listUsers() {
        return userService.listUsers();
    }

    @GetMapping("/roles")
    @Operation(summary = "List available RBAC roles")
    public List<RoleResponse> listRoles() {
        return userService.listRoles();
    }

    @PostMapping
    @Operation(summary = "Create a new platform user")
    public ResponseEntity<UserSummary> createUser(@Valid @RequestBody CreateUserRequest request) {
        UserSummary created = userService.createUser(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Update user name, active status, or assigned roles")
    public UserSummary updateUser(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateUserRequest request,
            @AuthenticationPrincipal AuthPrincipal actor) {
        return userService.updateUser(id, request, actor);
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Approve a pending self-signup role request and activate the account")
    public UserSummary approveUser(@PathVariable UUID id) {
        return userService.approveRequest(id);
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Reject a pending self-signup role request")
    public UserSummary rejectUser(@PathVariable UUID id) {
        return userService.rejectRequest(id);
    }

    @PostMapping("/{id}/reset-password")
    @Operation(summary = "Admin password reset (revokes all active sessions for the user)")
    public ResponseEntity<Void> resetPassword(
            @PathVariable UUID id,
            @Valid @RequestBody AdminResetPasswordRequest request) {
        userService.resetPassword(id, request.newPassword());
        return ResponseEntity.noContent().build();
    }
}
