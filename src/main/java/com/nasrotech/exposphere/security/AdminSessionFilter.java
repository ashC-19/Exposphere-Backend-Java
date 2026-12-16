package com.nasrotech.exposphere.security;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Checks every signed-in request (4.1): the session ends 8 hours after sign-in even when active (TC-4.1-07), a
 * disabled or removed user is signed out at once (TC-4.1-08), and role or temporary-password changes apply to open
 * sessions. Not a Spring bean on purpose, so it runs only inside the security filter chain.
 */
public class AdminSessionFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AdminSessionFilter.class);

    private final AdminUserRepository users;
    private final SecurityContextRepository repository;
    private final SecurityErrorWriter errors;
    private final Duration absolute;
    private final Clock clock;

    public AdminSessionFilter(AdminUserRepository users, SecurityContextRepository repository,
            SecurityErrorWriter errors, AppProperties props, Clock clock) {
        this.users = users;
        this.repository = repository;
        this.errors = errors;
        this.absolute = Duration.ofHours(props.getSecurity().getAbsoluteSessionHours());
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AdminPrincipal principal) {
            HttpSession session = request.getSession(false);
            Object signedInAt = session == null ? null : session.getAttribute(AdminSessions.SIGNED_IN_AT);
            if (!(signedInAt instanceof Instant start) || start.plus(absolute).isBefore(clock.instant())) {
                end(request, response, session, "Your session has expired. Please sign in again.");
                log.info("Session ended after {} hours (user {})", absolute.toHours(), principal.id());
                return;
            }
            AdminUser user = users.findById(principal.id()).orElse(null);
            if (user == null || !user.isEnabled()) {
                end(request, response, session, "Your session has ended. Please sign in again.");
                log.info("Session ended: account disabled or removed (user {})", principal.id());
                return;
            }
            AdminPrincipal current = AdminPrincipal.of(user);
            if (!current.equals(principal)) {
                AdminSessions.update(current, request, response, repository);
            }
        }
        chain.doFilter(request, response);
    }

    private void end(HttpServletRequest request, HttpServletResponse response, HttpSession session, String message)
            throws IOException {
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        errors.write(request, response, HttpStatus.UNAUTHORIZED, ErrorCode.SESSION_EXPIRED, message);
    }
}
