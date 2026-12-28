package com.platform.inventory.auth;

import java.util.List;
import java.util.UUID;

/**
 * Lightweight authenticated user identity stored in SecurityContextHolder per request.
 */
public record AuthPrincipal(
        UUID userId,
        String email,
        List<String> roles
) {
}
