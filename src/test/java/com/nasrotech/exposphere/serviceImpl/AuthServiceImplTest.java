package com.nasrotech.exposphere.serviceImpl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.exceptions.SignInFailedException;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.security.PasswordPolicy;
import com.nasrotech.exposphere.security.SignInRateLimiter;
import com.nasrotech.exposphere.service.AuditService;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

/** TC-4.1-03 (timing): a password check runs for unknown emails and locked accounts too, so answers take as long. */
class AuthServiceImplTest {

    private final AdminUserRepository users = mock(AdminUserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final Clock clock = Clock.systemUTC();
    private final AppProperties props = new AppProperties();
    private final AuthServiceImpl service;

    AuthServiceImplTest() {
        when(encoder.encode(any())).thenReturn("$2a$04$dummyhashdummyhashdummyhashdummyhashdummyhashdummyha");
        service = new AuthServiceImpl(users, encoder, new PasswordPolicy(), mock(AuditService.class),
                new SignInRateLimiter(clock, props), props, clock);
    }

    @Test
    void unknownEmailStillChecksAPassword() {
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.signIn("nobody@example.com", "Some-Password-123", "10.0.0.1"))
                .isInstanceOf(SignInFailedException.class);
        verify(encoder, times(1)).matches(any(), anyString());
    }

    @Test
    void lockedAccountStillChecksAPassword() {
        AdminUser user = new AdminUser();
        user.setId(7L);
        user.setEmail("locked@example.com");
        user.setRole(AdminRole.STAFF);
        user.setPasswordHash("$2a$04$hash");
        user.setLockedUntil(Instant.now().plusSeconds(600));
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(user));
        when(encoder.matches(any(), anyString())).thenReturn(true);
        assertThatThrownBy(() -> service.signIn("locked@example.com", "Right-Password-123", "10.0.0.2"))
                .isInstanceOf(SignInFailedException.class);
        verify(encoder, times(1)).matches(any(), anyString());
    }
}
