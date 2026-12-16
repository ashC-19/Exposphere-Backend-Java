package com.nasrotech.exposphere.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;

/** Starting and updating a signed-in session (4.1): new session id at sign-in, sign-in time for the 8-hour limit. */
public final class AdminSessions {

    /** Session attribute: when the user signed in (Instant). Sessions end 8 hours later, even when active. */
    public static final String SIGNED_IN_AT = "exposphere.signedInAt";

    private AdminSessions() {}

    /** After a successful sign-in: a new session id (no session fixation), the sign-in time and the user. */
    public static void start(AdminPrincipal principal, Instant now, HttpServletRequest request,
            HttpServletResponse response, SecurityContextRepository repository) {
        HttpSession session = request.getSession(true);
        request.changeSessionId();
        session.setAttribute(SIGNED_IN_AT, now);
        update(principal, request, response, repository);
    }

    /** Replaces the user kept in the session, e.g. after a password or role change. */
    public static void update(AdminPrincipal principal, HttpServletRequest request, HttpServletResponse response,
            SecurityContextRepository repository) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.authorities()));
        SecurityContextHolder.setContext(context);
        repository.saveContext(context, request, response);
    }
}
