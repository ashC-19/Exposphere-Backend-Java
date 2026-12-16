package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.exceptions.FieldValidationException;
import com.nasrotech.exposphere.exceptions.ResourceNotFoundException;
import com.nasrotech.exposphere.exceptions.SignInFailedException;
import com.nasrotech.exposphere.exceptions.TooManySignInsException;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.security.AdminPrincipal;
import com.nasrotech.exposphere.security.PasswordPolicy;
import com.nasrotech.exposphere.security.SignInRateLimiter;
import com.nasrotech.exposphere.service.AuditService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Staff sign-in (4.1). Every refusal gives the same message and runs one password check, so neither the answer nor
 * its timing shows whether an account exists, is locked or is disabled (TC-4.1-03). Logs carry the user id only.
 * Not one transaction on purpose: a failed attempt must be counted even though the request then fails.
 */
@Service
public class AuthServiceImpl implements com.nasrotech.exposphere.service.AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);
    static final String USER = "USER";

    private final AdminUserRepository users;
    private final PasswordEncoder encoder;
    private final PasswordPolicy policy;
    private final AuditService audit;
    private final SignInRateLimiter limiter;
    private final AppProperties.Security settings;
    private final Clock clock;
    /** A real hash of a random value, compared against when there is no account, to take the same time. */
    private final String dummyHash;

    public AuthServiceImpl(AdminUserRepository users, PasswordEncoder encoder, PasswordPolicy policy,
            AuditService audit, SignInRateLimiter limiter, AppProperties props, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.policy = policy;
        this.audit = audit;
        this.limiter = limiter;
        this.settings = props.getSecurity();
        this.clock = clock;
        this.dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    @Override
    public AdminPrincipal signIn(String email, String password, String remoteAddress) {
        Map<String, String> missing = new LinkedHashMap<>();
        if (email == null || email.isBlank()) {
            missing.put("email", "Enter your email address.");
        }
        if (password == null || password.isEmpty()) {
            missing.put("password", "Enter your password.");
        }
        if (!missing.isEmpty()) {
            throw new FieldValidationException(missing);
        }
        Optional<Duration> wait = limiter.retryAfter(remoteAddress);
        if (wait.isPresent()) {
            log.warn("Sign-in rate limit reached for an address");
            throw new TooManySignInsException(wait.get());
        }

        Instant now = clock.instant();
        Optional<AdminUser> found = users.findByEmailIgnoreCase(email.trim());
        if (found.isEmpty()) {
            encoder.matches(password, dummyHash);
            refuse(null, "unknown", "no such account", remoteAddress);
        }
        AdminUser user = found.get();
        boolean matches = encoder.matches(password, user.getPasswordHash());
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            refuse(user, user.getEmail(), "account locked", remoteAddress);
        }
        if (!matches) {
            countFailure(user, now);
            refuse(user, user.getEmail(), "wrong password", remoteAddress);
        }
        if (!user.isEnabled()) {
            refuse(user, user.getEmail(), "account disabled", remoteAddress);
        }

        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        user.setLastSignInAt(now);
        users.save(user);
        audit.recordAs(user.getId(), user.getEmail(), AuditAction.SIGN_IN, USER, String.valueOf(user.getId()), null);
        log.info("Signed in (user {})", user.getId());
        return AdminPrincipal.of(user);
    }

    private void countFailure(AdminUser user, Instant now) {
        int attempts = user.getFailedAttempts() + 1;
        if (attempts >= settings.getMaxFailedSignIns()) {
            user.setFailedAttempts(0);
            user.setLockedUntil(now.plus(Duration.ofMinutes(settings.getLockMinutes())));
            audit.recordAs(user.getId(), user.getEmail(), AuditAction.ACCOUNT_LOCKED, USER,
                    String.valueOf(user.getId()), "locked for " + settings.getLockMinutes() + " minutes");
            log.warn("Account locked for {} minutes after {} failed sign-ins (user {})", settings.getLockMinutes(),
                    attempts, user.getId());
        } else {
            user.setFailedAttempts(attempts);
        }
        users.save(user);
    }

    private void refuse(AdminUser user, String actorLabel, String reason, String remoteAddress) {
        limiter.recordFailure(remoteAddress);
        Long id = user == null ? null : user.getId();
        audit.recordAs(id, actorLabel, AuditAction.SIGN_IN_FAILED, USER, id == null ? null : String.valueOf(id),
                reason);
        if (id == null) {
            log.info("Sign-in failed ({})", reason);
        } else {
            log.info("Sign-in failed ({}, user {})", reason, id);
        }
        throw new SignInFailedException();
    }

    @Override
    public void signOut(AdminPrincipal principal) {
        audit.recordAs(principal.id(), principal.email(), AuditAction.SIGN_OUT, USER, String.valueOf(principal.id()),
                null);
        log.info("Signed out (user {})", principal.id());
    }

    @Override
    public AdminPrincipal changePassword(Long userId, String currentPassword, String newPassword) {
        AdminUser user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (currentPassword == null || !encoder.matches(currentPassword, user.getPasswordHash())) {
            throw FieldValidationException.of("currentPassword", "Your current password is not correct.");
        }
        Optional<String> problem = policy.problem(newPassword, user.getEmail());
        if (problem.isPresent()) {
            throw FieldValidationException.of("newPassword", problem.get());
        }
        if (newPassword.equals(currentPassword)) {
            throw FieldValidationException.of("newPassword", "Choose a password different from your current one.");
        }
        user.setPasswordHash(encoder.encode(newPassword));
        user.setMustChangePassword(false);
        user.setPasswordChangedAt(clock.instant());
        users.save(user);
        audit.recordAs(user.getId(), user.getEmail(), AuditAction.PASSWORD_CHANGED, USER,
                String.valueOf(user.getId()), null);
        log.info("Password changed (user {})", user.getId());
        return AdminPrincipal.of(user);
    }
}
