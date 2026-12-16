package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.CSRF_HEADER;
import static com.nasrotech.exposphere.support.AdminTestSupport.PASSWORD;
import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static com.nasrotech.exposphere.support.AdminTestSupport.csrf;
import static com.nasrotech.exposphere.support.AdminTestSupport.signIn;
import static com.nasrotech.exposphere.support.AdminTestSupport.signedIn;
import static com.nasrotech.exposphere.support.AdminTestSupport.withCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.repositories.AuditLogRepository;
import com.nasrotech.exposphere.security.AdminSessions;
import com.nasrotech.exposphere.support.TestAdminEndpoints;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Sub-module 4.1: sign-in, sessions, CSRF, lockout, roles and temporary passwords. Every test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestAdminEndpoints.class)
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class AuthControllerTest {

    static final String LOGIN = "/api/v1/auth/login";
    static final String ME = "/api/v1/auth/me";
    static final String PING = "/api/v1/admin/test/ping";
    static final String GENERIC = "The email or password is not correct. After 5 failed attempts the account is locked "
            + "for 15 minutes.";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private AdminUserRepository users;
    @Autowired private AuditLogRepository audit;
    @Autowired private PasswordEncoder encoder;
    @Autowired private ServerProperties server;

    private AdminUser staff() {
        return createUser(users, encoder, AdminRole.STAFF);
    }

    // TC-4.1-02
    @Test
    void signInWithCorrectCredentialsStartsASession() throws Exception {
        AdminUser user = staff();
        MockHttpSession session = new MockHttpSession();
        String before = session.getId();

        signIn(mockMvc, json, session, user.getEmail().toUpperCase(), PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].user.email").value(user.getEmail()))
                .andExpect(jsonPath("$.respBody[0].user.displayName").value("Test staff"))
                .andExpect(jsonPath("$.respBody[0].user.role").value("STAFF"))
                .andExpect(jsonPath("$.respBody[0].user.mustChangePassword").value(false))
                .andExpect(jsonPath("$.respBody[0].user.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.respBody[0].csrfToken").isString());

        assertThat(session.getId()).as("new session id at sign-in (no session fixation)").isNotEqualTo(before);
        mockMvc.perform(get(ME).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].email").value(user.getEmail()))
                .andExpect(jsonPath("$.respBody[0].passwordHash").doesNotExist());
        assertThat(users.findById(user.getId()).orElseThrow().getLastSignInAt()).isNotNull();
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.SIGN_IN
                && user.getId().equals(e.getActorUserId()));
    }

    // TC-4.1-03
    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswer() throws Exception {
        AdminUser user = staff();
        String wrongPassword = signIn(mockMvc, json, new MockHttpSession(), user.getEmail(), "Not-The-Password-99")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("SEC_401"))
                .andExpect(jsonPath("$.errors[0].message").value(GENERIC))
                .andReturn().getResponse().getContentAsString();
        String unknownEmail = signIn(mockMvc, json, new MockHttpSession(), "nobody@example.com", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].message").value(GENERIC))
                .andReturn().getResponse().getContentAsString();
        assertThat(strip(wrongPassword)).isEqualTo(strip(unknownEmail));
    }

    @Test
    void blankFieldsAreRejectedWithoutEchoingValues() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = csrf(mockMvc, json, session);
        mockMvc.perform(post(LOGIN).session(session).header(CSRF_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", " ", "password", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VAL_001"))
                .andExpect(jsonPath("$.errors[*].rejectedValue").isEmpty());
    }

    // TC-4.1-04
    @Test
    void fiveFailuresLockTheAccountEvenForTheRightPassword() throws Exception {
        AdminUser user = staff();
        for (int i = 0; i < 5; i++) {
            signIn(mockMvc, json, new MockHttpSession(), user.getEmail(), "Wrong-Password-" + i + "xx")
                    .andExpect(status().isUnauthorized());
        }
        signIn(mockMvc, json, new MockHttpSession(), user.getEmail(), PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].message").value(GENERIC));

        AdminUser locked = users.findById(user.getId()).orElseThrow();
        assertThat(locked.getLockedUntil()).isAfter(Instant.now().plus(Duration.ofMinutes(14)));
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.ACCOUNT_LOCKED
                && user.getId().equals(e.getActorUserId()));

        locked.setLockedUntil(Instant.now().minusSeconds(1)); // the 15 minutes have passed
        users.saveAndFlush(locked);
        signIn(mockMvc, json, new MockHttpSession(), user.getEmail(), PASSWORD).andExpect(status().isOk());
        assertThat(users.findById(user.getId()).orElseThrow().getFailedAttempts()).isZero();
    }

    // TC-4.1-05 (and TC-4.1-10 for the public side)
    @Test
    void adminEndpointsNeedASessionAndTheRightRole() throws Exception {
        mockMvc.perform(get(PING))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("SEC_401"));
        MockHttpSession session = signedIn(mockMvc, json, staff());
        mockMvc.perform(get(PING).session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/test/admin-only").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("SEC_403"));

        MockHttpSession admin = signedIn(mockMvc, json, createUser(users, encoder, AdminRole.ADMIN));
        mockMvc.perform(get("/api/v1/admin/test/admin-only").session(admin)).andExpect(status().isOk());
    }

    // TC-4.1-06
    @Test
    void changesWithoutTheCsrfTokenAreRefused() throws Exception {
        mockMvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "a@example.com", "password", PASSWORD))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("SEC_419"));

        MockHttpSession session = signedIn(mockMvc, json, staff());
        mockMvc.perform(post(PING).session(session)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("SEC_419"));
        mockMvc.perform(post(PING).session(session).header(CSRF_HEADER, "made-up-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(mockMvc, json, session, post(PING))).andExpect(status().isOk());
    }

    // TC-4.1-07
    @Test
    void signOutEndsTheSession() throws Exception {
        AdminUser user = staff();
        MockHttpSession session = signedIn(mockMvc, json, user);
        mockMvc.perform(withCsrf(mockMvc, json, session, post("/api/v1/auth/logout"))).andExpect(status().isOk());
        assertThat(session.isInvalid()).isTrue();
        mockMvc.perform(get(ME).session(session)).andExpect(status().isUnauthorized());
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.SIGN_OUT
                && user.getId().equals(e.getActorUserId()));
    }

    // TC-4.1-07
    @Test
    void sessionsEndAfterEightHoursEvenWhenActive() throws Exception {
        MockHttpSession session = signedIn(mockMvc, json, staff());
        session.setAttribute(AdminSessions.SIGNED_IN_AT, Instant.now().minus(Duration.ofHours(8)).minusSeconds(1));
        mockMvc.perform(get(ME).session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("SEC_440"));
        assertThat(session.isInvalid()).isTrue();
    }

    // TC-4.1-07
    @Test
    void idleSessionsEndAfterThirtyMinutes() {
        assertThat(server.getServlet().getSession().getTimeout()).isEqualTo(Duration.ofMinutes(30));
        assertThat(server.getServlet().getSession().getCookie().getHttpOnly()).isTrue();
    }

    // TC-4.1-08
    @Test
    void disablingAUserEndsTheirOpenSession() throws Exception {
        AdminUser user = staff();
        MockHttpSession session = signedIn(mockMvc, json, user);
        user = users.findById(user.getId()).orElseThrow();
        user.setEnabled(false);
        users.saveAndFlush(user);

        mockMvc.perform(get(PING).session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("SEC_440"));
        signIn(mockMvc, json, new MockHttpSession(), user.getEmail(), PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].message").value(GENERIC));
    }

    @Test
    void roleChangesApplyToOpenSessions() throws Exception {
        AdminUser user = createUser(users, encoder, AdminRole.ADMIN);
        MockHttpSession session = signedIn(mockMvc, json, user);
        mockMvc.perform(get("/api/v1/admin/test/admin-only").session(session)).andExpect(status().isOk());
        user = users.findById(user.getId()).orElseThrow();
        user.setRole(AdminRole.STAFF);
        users.saveAndFlush(user);
        mockMvc.perform(get("/api/v1/admin/test/admin-only").session(session)).andExpect(status().isForbidden());
    }

    // TC-4.1-09
    @Test
    void temporaryPasswordMustBeChangedFirst() throws Exception {
        AdminUser user = createUser(users, encoder, AdminRole.STAFF, "temp-" + System.nanoTime() + "@example.com",
                true);
        MockHttpSession session = signedIn(mockMvc, json, user);
        mockMvc.perform(get(ME).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].mustChangePassword").value(true));
        mockMvc.perform(get(PING).session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("SEC_428"));

        String newPassword = "Brand-New-Passphrase-77";
        mockMvc.perform(withCsrf(mockMvc, json, session, post("/api/v1/auth/password"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("currentPassword", PASSWORD,
                                "newPassword", newPassword))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].mustChangePassword").value(false));
        mockMvc.perform(get(PING).session(session)).andExpect(status().isOk());

        AdminUser changed = users.findById(user.getId()).orElseThrow();
        assertThat(changed.isMustChangePassword()).isFalse();
        assertThat(changed.getPasswordHash()).startsWith("$2").doesNotContain(newPassword);
        assertThat(encoder.matches(newPassword, changed.getPasswordHash())).isTrue();
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.PASSWORD_CHANGED);
    }

    // TC-4.1-09
    @Test
    void weakOrWrongPasswordsAreRefusedOnChange() throws Exception {
        MockHttpSession session = signedIn(mockMvc, json, staff());
        mockMvc.perform(withCsrf(mockMvc, json, session, post("/api/v1/auth/password"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("currentPassword", PASSWORD,
                                "newPassword", "short1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("newPassword"))
                .andExpect(jsonPath("$.errors[0].message").value("Use at least 12 characters."))
                .andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist());
        mockMvc.perform(withCsrf(mockMvc, json, session, post("/api/v1/auth/password"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("currentPassword", "Not-The-Password-99",
                                "newPassword", "Another-Good-Passphrase-8"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("currentPassword"));
    }

    // TC-4.1-10
    @Test
    void publicEndpointsNeedNoSignInOrCsrf() throws Exception {
        mockMvc.perform(get("/api/v1/health")).andExpect(status().isOk());
        // Enquiries are switched off in this test: 503 from the service, not 401/403 from security.
        mockMvc.perform(post("/api/v1/enquiries").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(EnquiryControllerTest.body())))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errors[0].code").value("ENQ_503"));
    }

    // TC-4.1-11
    @Test
    void logsNeverContainPasswordsHashesOrSessionIds(CapturedOutput output) throws Exception {
        int start = output.getAll().length();
        AdminUser user = staff();
        signIn(mockMvc, json, new MockHttpSession(), user.getEmail(), "Wrong-Password-Typed-1");
        MockHttpSession session = signedIn(mockMvc, json, user);
        mockMvc.perform(withCsrf(mockMvc, json, session, post("/api/v1/auth/logout")));

        String log = output.getAll().substring(start);
        assertThat(log).contains("Sign-in failed").contains("Signed in");
        // MockMvc session ids are short counters; real session ids are checked in AuthCookieServerTest.
        assertThat(log).doesNotContain(PASSWORD, "Wrong-Password-Typed-1", user.getPasswordHash(), user.getEmail());
    }

    private static String strip(String body) {
        return body.replaceAll("\"timestamp\":\"[^\"]*\"", "").replaceAll("\"correlationId\":\"[^\"]*\"", "");
    }
}
