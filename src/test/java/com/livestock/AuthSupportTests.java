package com.livestock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import jakarta.servlet.http.HttpSession;

@ExtendWith(MockitoExtension.class)
class AuthSupportTests {

    @Mock
    private ObjectProvider<UserRepository> userRepositoryProvider;

    @Mock
    private UserRepository userRepository;

    @Mock
    private HttpSession session;

    @InjectMocks
    private AuthSupport auth;

    @Test
    void deletedAccountCannotKeepAdministratorRoleInStaleSession() {
        when(session.getAttribute("userEmail")).thenReturn("deleted@example.com");
        when(session.getAttribute("userRole")).thenReturn("ADMIN");
        when(userRepositoryProvider.getIfAvailable()).thenReturn(userRepository);
        when(userRepository.findByEmailIgnoreCase("deleted@example.com")).thenReturn(Optional.empty());

        assertNull(auth.currentUserRole(session));
        verify(session).invalidate();
        verify(session, never()).setAttribute("userRole", "USER");
    }


    @Test
    void deletedAccountCannotUseAnExistingSessionForApiAccess() {
        when(session.getAttribute("userEmail")).thenReturn("deleted@example.com");
        when(session.getAttribute("userRole")).thenReturn("USER");
        when(userRepositoryProvider.getIfAvailable()).thenReturn(userRepository);
        when(userRepository.findByEmailIgnoreCase("deleted@example.com")).thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () -> auth.requireEmail(session));
        verify(session).invalidate();
    }

    @Test
    void currentDatabaseRoleOverridesStaleSessionRole() {
        User user = new User();
        user.setEmail("member@example.com");
        user.setRole("BUYER");
        when(session.getAttribute("userEmail")).thenReturn("member@example.com");
        when(session.getAttribute("userRole")).thenReturn("ADMIN");
        when(userRepositoryProvider.getIfAvailable()).thenReturn(userRepository);
        when(userRepository.findByEmailIgnoreCase("member@example.com")).thenReturn(Optional.of(user));

        assertEquals("BUYER", auth.currentUserRole(session));
        verify(session).setAttribute("userRole", "BUYER");
    }
}
