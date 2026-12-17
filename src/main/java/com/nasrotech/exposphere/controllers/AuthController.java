package com.nasrotech.exposphere.controllers;

import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.models.ChangePasswordRequest;
import com.nasrotech.exposphere.models.CsrfTokenResponse;
import com.nasrotech.exposphere.models.CurrentUser;
import com.nasrotech.exposphere.models.LoginRequest;
import com.nasrotech.exposphere.models.SignInResult;
import com.nasrotech.exposphere.security.AdminPrincipal;
import com.nasrotech.exposphere.security.AdminSessions;
import com.nasrotech.exposphere.service.AuthService;
import com.nasrotech.exposphere.utils.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Staff sign-in for the admin app (session cookie + CSRF token)")
public class AuthController {

    private final AuthService authService;
    private final CsrfTokenRepository csrfRepository;
    private final SecurityContextRepository contextRepository;
    /** Read as a plain setting (not ServerProperties, which only exists with a web server: create-admin has none). */
    @Value("${server.servlet.session.cookie.name}")
    private String sessionCookieName;
    private final Clock clock;

    @GetMapping("/csrf")
    @Operation(summary = "CSRF token for this session",
            description = "Call before signing in. Send the token in the X-CSRF-TOKEN header with every change.")
    public ResponseEntity<BaseResponse> csrf(HttpServletRequest request, HttpServletResponse response) {
        CsrfToken token = csrfRepository.loadToken(request);
        if (token == null) {
            token = csrfRepository.generateToken(request);
            csrfRepository.saveToken(token, request, response);
        }
        return ResponseBuilder.success(List.of(new CsrfTokenResponse(token.getToken(), token.getHeaderName())),
                "CSRF token");
    }

    @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Sign in", description = "Starts a session (cookie EXPOSPHERE_SESSION). The answer carries "
            + "a new CSRF token. 5 failed attempts lock the account for 15 minutes.")
    @ApiResponse(responseCode = "200", description = "respBody[0] = {user, csrfToken}")
    @ApiResponse(responseCode = "401", description = "SEC_401: email or password not correct (one message for "
            + "every reason)")
    @ApiResponse(responseCode = "403", description = "SEC_419: CSRF token missing or out of date")
    @ApiResponse(responseCode = "429", description = "REQ_429: too many failed sign-ins from this network")
    public ResponseEntity<BaseResponse> login(@RequestBody LoginRequest body, HttpServletRequest request,
            HttpServletResponse response) {
        AdminPrincipal principal = authService.signIn(body.email(), body.password(), request.getRemoteAddr());
        AdminSessions.start(principal, clock.instant(), request, response, contextRepository);
        return ResponseBuilder.success(List.of(new SignInResult(CurrentUser.of(principal),
                newCsrfToken(request, response))), "Signed in");
    }

    @PostMapping("/logout")
    @Operation(summary = "Sign out", description = "Ends the session on the server.")
    public ResponseEntity<BaseResponse> logout(@AuthenticationPrincipal AdminPrincipal principal,
            HttpServletRequest request, HttpServletResponse response) {
        authService.signOut(principal);
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        Cookie expired = new Cookie(sessionCookieName, "");
        expired.setPath("/");
        expired.setMaxAge(0);
        expired.setHttpOnly(true);
        response.addCookie(expired);
        return ResponseBuilder.success(List.of(), "Signed out");
    }

    @GetMapping("/me")
    @Operation(summary = "The signed-in user", description = "401 when the session has ended.")
    public ResponseEntity<BaseResponse> me(@AuthenticationPrincipal AdminPrincipal principal) {
        return ResponseBuilder.success(List.of(CurrentUser.of(principal)), "Signed-in user");
    }

    @PostMapping(path = "/password", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Change password", description = "Needs the current password. 12 to 64 characters, not a "
            + "common password, not the email name. Clears a temporary password.")
    @ApiResponse(responseCode = "400", description = "VAL_001 on currentPassword or newPassword")
    public ResponseEntity<BaseResponse> changePassword(@AuthenticationPrincipal AdminPrincipal principal,
            @RequestBody ChangePasswordRequest body, HttpServletRequest request, HttpServletResponse response) {
        AdminPrincipal updated = authService.changePassword(principal.id(), body.currentPassword(),
                body.newPassword());
        request.changeSessionId();
        AdminSessions.update(updated, request, response, contextRepository);
        return ResponseBuilder.success(List.of(CurrentUser.of(updated)), "Password changed");
    }

    /** A fresh CSRF token after sign-in, so a token seen before sign-in cannot be reused. */
    private String newCsrfToken(HttpServletRequest request, HttpServletResponse response) {
        csrfRepository.saveToken(null, request, response);
        CsrfToken token = csrfRepository.generateToken(request);
        csrfRepository.saveToken(token, request, response);
        return token.getToken();
    }
}
