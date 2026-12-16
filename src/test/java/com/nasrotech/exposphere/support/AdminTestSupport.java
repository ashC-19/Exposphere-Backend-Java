package com.nasrotech.exposphere.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Test helpers for admin sign-in (4.1): fake staff accounts and a browser-like session with its CSRF token. */
public final class AdminTestSupport {

    public static final String PASSWORD = "Correct-Horse-Battery-42";
    public static final String CSRF_HEADER = "X-CSRF-TOKEN";

    private AdminTestSupport() {}

    public static AdminUser createUser(AdminUserRepository users, PasswordEncoder encoder, AdminRole role) {
        return createUser(users, encoder, role, "staff-" + UUID.randomUUID() + "@example.com", false);
    }

    public static AdminUser createUser(AdminUserRepository users, PasswordEncoder encoder, AdminRole role,
            String email, boolean mustChangePassword) {
        AdminUser user = new AdminUser();
        user.setEmail(email);
        user.setDisplayName("Test " + role.name().toLowerCase());
        user.setPasswordHash(encoder.encode(PASSWORD));
        user.setRole(role);
        user.setMustChangePassword(mustChangePassword);
        return users.saveAndFlush(user);
    }

    /** Asks the backend for a CSRF token for this session, as the admin app does before signing in. */
    public static String csrf(MockMvc mockMvc, ObjectMapper json, MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/auth/csrf").session(session)).andReturn();
        JsonNode body = json.readTree(result.getResponse().getContentAsString());
        return body.at("/respBody/0/token").asText();
    }

    public static ResultActions signIn(MockMvc mockMvc, ObjectMapper json, MockHttpSession session, String email,
            String password) throws Exception {
        return signInFrom(mockMvc, json, session, email, password, randomAddress());
    }

    public static ResultActions signInFrom(MockMvc mockMvc, ObjectMapper json, MockHttpSession session, String email,
            String password, String address) throws Exception {
        String token = csrf(mockMvc, json, session);
        return mockMvc.perform(post("/api/v1/auth/login").session(session)
                .with(fromAddress(address))
                .header(CSRF_HEADER, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", password))));
    }

    /** Each sign-in comes from its own address, so the shared sign-in limiter does not join tests together. */
    public static String randomAddress() {
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        return "10." + r.nextInt(256) + "." + r.nextInt(256) + "." + r.nextInt(1, 255);
    }

    public static org.springframework.test.web.servlet.request.RequestPostProcessor fromAddress(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    /** Signs in and returns the session, failing the test if sign-in did not succeed. */
    public static MockHttpSession signedIn(MockMvc mockMvc, ObjectMapper json, AdminUser user) throws Exception {
        MockHttpSession session = new MockHttpSession();
        int status = signIn(mockMvc, json, session, user.getEmail(), PASSWORD).andReturn().getResponse().getStatus();
        if (status != 200) {
            throw new AssertionError("Sign-in failed with " + status);
        }
        return session;
    }

    /** Adds the session and a fresh CSRF token, as the admin app does for every change. */
    public static MockHttpServletRequestBuilder withCsrf(MockMvc mockMvc, ObjectMapper json, MockHttpSession session,
            MockHttpServletRequestBuilder request) throws Exception {
        return request.session(session).header(CSRF_HEADER, csrf(mockMvc, json, session));
    }
}
