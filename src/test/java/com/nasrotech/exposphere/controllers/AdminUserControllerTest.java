package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static com.nasrotech.exposphere.support.AdminTestSupport.signIn;
import static com.nasrotech.exposphere.support.AdminTestSupport.signedIn;
import static com.nasrotech.exposphere.support.AdminTestSupport.withCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.repositories.AuditLogRepository;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Sub-module 4.2: user management for ADMIN (TC-4.2-10, Q-4.1-4). Every test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class AdminUserControllerTest {

    static final String URL = "/api/v1/admin/users";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private AdminUserRepository users;
    @Autowired private AuditLogRepository audit;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private com.nasrotech.exposphere.service.AdminUserService userService;

    private AdminUser admin;
    private MockHttpSession session;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("DELETE FROM admin_users"); // rolled back after each test: this admin is the only one
        admin = createUser(users, encoder, AdminRole.ADMIN);
        session = signedIn(mockMvc, json, admin);
    }

    private MockHttpServletRequestBuilder change(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return withCsrf(mockMvc, json, session, request).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body));
    }

    private long version(Long id) {
        return users.findById(id).orElseThrow().getVersion();
    }

    @Test
    void adminAddsAUserWithATemporaryPasswordShownOnce(CapturedOutput output) throws Exception {
        String body = mockMvc.perform(change(post(URL), Map.of("email", " New.Person@Example.com ",
                        "displayName", "New Person", "role", "STAFF")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.respBody[0].user.email").value("new.person@example.com"))
                .andExpect(jsonPath("$.respBody[0].user.mustChangePassword").value(true))
                .andExpect(jsonPath("$.respBody[0].user.passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String temporary = json.readTree(body).at("/respBody/0/temporaryPassword").asText();
        assertThat(temporary).hasSizeGreaterThanOrEqualTo(16);
        assertThat(output.getAll()).doesNotContain(temporary);

        signIn(mockMvc, json, new MockHttpSession(), "new.person@example.com", temporary)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].user.mustChangePassword").value(true));
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.USER_CREATED
                && admin.getId().equals(e.getActorUserId()));

        mockMvc.perform(change(post(URL), Map.of("email", "NEW.person@example.com", "displayName", "Again",
                        "role", "STAFF")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].message").value("An account with this email already exists."));
        mockMvc.perform(change(post(URL), Map.of("email", "bad", "displayName", "", "role", "OWNER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(3));
    }

    @Test
    void listShowsAccountsWithoutSecrets() throws Exception {
        createUser(users, encoder, AdminRole.STAFF);
        String body = mockMvc.perform(get(URL).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("passwordHash", "$2a$");
    }

    @Test
    void adminDisablesEnablesAndChangesRoles() throws Exception {
        AdminUser staff = createUser(users, encoder, AdminRole.STAFF);
        mockMvc.perform(change(patch(URL + "/" + staff.getId()), Map.of("enabled", false,
                        "version", version(staff.getId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].enabled").value(false));
        mockMvc.perform(change(patch(URL + "/" + staff.getId()), Map.of("enabled", true, "role", "ADMIN",
                        "displayName", "Promoted", "version", version(staff.getId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].role").value("ADMIN"))
                .andExpect(jsonPath("$.respBody[0].displayName").value("Promoted"));
        assertThat(audit.findAll()).extracting(e -> e.getAction())
                .contains(AuditAction.USER_DISABLED, AuditAction.USER_ENABLED, AuditAction.USER_ROLE_CHANGED);

        mockMvc.perform(change(patch(URL + "/" + staff.getId()), Map.of("enabled", false, "version", 0)))
                .andExpect(status().isConflict());
    }

    @Test
    void youCannotDisableOrDemoteYourself() throws Exception {
        mockMvc.perform(change(patch(URL + "/" + admin.getId()), Map.of("enabled", false,
                        "version", version(admin.getId()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("You cannot disable or demote your own account."));
        mockMvc.perform(change(patch(URL + "/" + admin.getId()), Map.of("role", "STAFF",
                        "version", version(admin.getId()))))
                .andExpect(status().isBadRequest());
        // Changing your own display name is fine.
        mockMvc.perform(change(patch(URL + "/" + admin.getId()), Map.of("displayName", "Renamed",
                        "version", version(admin.getId()))))
                .andExpect(status().isOk());
    }

    @Test
    void atLeastOneActiveAdminAlwaysRemains() {
        // Reachable only by a second admin acting on the last one at the same moment; the service guards it anyway.
        AdminUser other = createUser(users, encoder, AdminRole.STAFF);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> userService.update(other.getId(), admin.getId(),
                        new com.nasrotech.exposphere.models.AdminUserUpdate(null, null, false, version(admin.getId()))))
                .hasMessage("At least one active ADMIN must remain.");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> userService.update(other.getId(), admin.getId(),
                        new com.nasrotech.exposphere.models.AdminUserUpdate(null, "STAFF", null, version(admin.getId()))))
                .hasMessage("At least one active ADMIN must remain.");
    }

    @Test
    void resetPasswordGivesANewTemporaryPasswordAndUnlocks() throws Exception {
        AdminUser staff = createUser(users, encoder, AdminRole.STAFF);
        staff.setLockedUntil(java.time.Instant.now().plusSeconds(900));
        users.saveAndFlush(staff);
        String body = mockMvc.perform(withCsrf(mockMvc, json, session,
                        post(URL + "/" + staff.getId() + "/reset-password")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode result = json.readTree(body).at("/respBody/0");
        String temporary = result.get("temporaryPassword").asText();
        AdminUser after = users.findById(staff.getId()).orElseThrow();
        assertThat(after.isMustChangePassword()).isTrue();
        assertThat(after.getLockedUntil()).isNull();
        assertThat(encoder.matches(temporary, after.getPasswordHash())).isTrue();
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.USER_PASSWORD_RESET);
    }

    @Test
    void staffCannotManageUsers() throws Exception {
        MockHttpSession staff = signedIn(mockMvc, json, createUser(users, encoder, AdminRole.STAFF));
        mockMvc.perform(get(URL).session(staff)).andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(mockMvc, json, staff, post(URL)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x@example.com\",\"displayName\":\"X\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }
}
