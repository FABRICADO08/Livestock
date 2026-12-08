package com.livestock;

import java.util.Optional;

/** Shared user display-name lookup for API controllers. */
final class UserDisplayNameSupport {

    private UserDisplayNameSupport() {
    }

    static String resolve(UserRepository userRepository, String email) {
        if (email == null || email.isBlank()) {
            return email;
        }
        Optional<User> user = userRepository.findByEmailIgnoreCase(email.trim());
        return user.map(User::getName)
                .filter(name -> name != null && !name.isBlank())
                .orElse(email);
    }
}
