package com.livestock;

import java.util.Optional;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Shared helpers for session-based authentication and environment configuration.
 * Secrets must be supplied by the deployment environment or secret manager.
 */
@Component
public class AuthSupport {

    private final ObjectProvider<UserRepository> userRepository;

    public AuthSupport(ObjectProvider<UserRepository> userRepository) {
        this.userRepository = userRepository;
    }

    public String getConfigValue(String key) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? null : value.trim();
    }

    public String currentUserEmail(HttpSession session) {
        Object email = session == null ? null : session.getAttribute("userEmail");
        return email instanceof String ? (String) email : null;
    }

    public String currentUserRole(HttpSession session) {
        String email = currentUserEmail(session);
        if (email == null || email.isBlank()) {
            return null;
        }
        String fallbackRole = session == null ? null : (String) session.getAttribute("userRole");
        String role = resolveRole(email, fallbackRole);
        if (role == null) {
            // A deleted account must not retain access through an old session.
            if (session != null) {
                session.invalidate();
            }
            return null;
        }
        if (session != null) {
            session.setAttribute("userRole", role);
        }
        return role;
    }

    public String requireEmail(HttpSession session) {
        String email = currentUserEmail(session);
        if (email == null || email.isBlank() || currentUserRole(session) == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return email;
    }

    public void requireAdmin(HttpSession session) {
        requireEmail(session);
        String role = currentUserRole(session);
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
        }
    }

    public String normalizeRole(String role) {
        if (role == null || role.isBlank()) {
            return "USER";
        }
        String normalized = role.trim().toUpperCase();
        if ("ADMIN".equals(normalized) || "ADMINISTRATOR".equals(normalized)) {
            return "ADMIN";
        }
        if ("BUYER".equals(normalized) || "CUSTOMER".equals(normalized)) {
            return "BUYER";
        }
        return "USER";
    }

    public boolean isValidRole(String role) {
        if (role == null || role.isBlank()) {
            return false;
        }
        String normalized = role.trim().toUpperCase();
        return "ADMIN".equals(normalized) || "USER".equals(normalized) || "BUYER".equals(normalized);
    }

    private String resolveRole(String email, String fallbackRole) {
        UserRepository repo = userRepository.getIfAvailable();
        if (repo != null) {
            // Fail closed when the account has been removed: a stale session
            // must never retain the role it held before deletion.
            return repo.findByEmailIgnoreCase(email)
                    .map(user -> normalizeRole(user.getRole()))
                    .orElse(null);
        }
        return normalizeRole(fallbackRole);
    }
}
