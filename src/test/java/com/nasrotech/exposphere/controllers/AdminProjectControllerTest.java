package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static com.nasrotech.exposphere.support.AdminTestSupport.signedIn;
import static com.nasrotech.exposphere.support.AdminTestSupport.withCsrf;
import static com.nasrotech.exposphere.support.ContentTestData.asset;
import static com.nasrotech.exposphere.support.ContentTestData.project;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.repositories.AuditLogRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Sub-module 5.2: project management, approval workflow, publish rules and revisions. Rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminProjectControllerTest {

    static final String URL = "/api/v1/admin/projects";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private AdminUserRepository users;
    @Autowired private AuditLogRepository audit;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private jakarta.persistence.EntityManager entityManager;

    private MockHttpSession staff;
    private MockHttpSession admin;
    private long cover;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("DELETE FROM project_live_assets");
        jdbc.update("DELETE FROM gallery_items");
        jdbc.update("DELETE FROM projects");
        staff = signedIn(mockMvc, json, createUser(users, encoder, AdminRole.STAFF));
        admin = signedIn(mockMvc, json, createUser(users, encoder, AdminRole.ADMIN));
        cover = asset(jdbc, "A stage lit in gold");
    }

    private ResultActions send(MockHttpSession session, MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        return mockMvc.perform(withCsrf(mockMvc, json, session, request).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).path("respBody").get(0);
    }

    private JsonNode create(Map<String, Object> project) throws Exception {
        return body(send(staff, post(URL), project).andExpect(status().isCreated()));
    }

    private JsonNode act(MockHttpSession who, JsonNode project, String action) throws Exception {
        return body(send(who, post(URL + "/" + project.path("id").asLong() + "/actions"),
                Map.of("action", action, "version", project.path("version").asLong())).andExpect(status().isOk()));
    }

    private JsonNode published(Map<String, Object> project) throws Exception {
        JsonNode p = create(project);
        p = act(staff, p, "SUBMIT");
        p = act(admin, p, "APPROVE");
        return act(admin, p, "PUBLISH");
    }

    // TC-5.2-01
    @Test
    void createsDraftsAndChecksEveryField() throws Exception {
        send(staff, post(URL), project("sample-launch", cover))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.respBody[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.respBody[0].live").value(false))
                .andExpect(jsonPath("$.respBody[0].cover.url").value(containsString("/media/")))
                .andExpect(jsonPath("$.respBody[0].images[0].caption").value("Stage"))
                .andExpect(jsonPath("$.respBody[0].services[0]").value("brand-activations"))
                .andExpect(jsonPath("$.respBody[0].allowedActions", containsInAnyOrder("SUBMIT")))
                .andExpect(jsonPath("$.respBody[0].permission.givenBy").value("Sample Client Co."));

        Map<String, Object> bad = project("Bad Slug", cover);
        bad.put("title", " ");
        bad.put("category", "space-launches");
        bad.put("overview", "x".repeat(1501));
        bad.put("services", List.of("unknown-service"));
        bad.put("coverAssetId", 999_999);
        send(staff, post(URL), bad)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("title", "slug", "category", "overview",
                        "services", "coverAssetId")));

        send(staff, post(URL), project("sample-launch", cover))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("slug"))
                .andExpect(jsonPath("$.errors[0].message").value("Another project already uses this address."));
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.CONTENT_CREATED);
    }

    // TC-5.2-02
    @Test
    void movesThroughTheWorkflowWithTheRightRoles() throws Exception {
        JsonNode p = create(project("workflow", cover));
        p = act(staff, p, "SUBMIT");
        assertThat(p.path("status").asText()).isEqualTo("IN_REVIEW");

        send(staff, post(URL + "/" + p.path("id").asLong() + "/actions"),
                Map.of("action", "APPROVE", "version", p.path("version").asLong()))
                .andExpect(status().isForbidden());

        p = act(admin, p, "APPROVE");
        assertThat(p.path("status").asText()).isEqualTo("APPROVED");
        send(admin, post(URL + "/" + p.path("id").asLong() + "/actions"),
                Map.of("action", "SUBMIT", "version", p.path("version").asLong()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value(containsString("PUBLISH")));
        p = act(admin, p, "PUBLISH");
        assertThat(p.path("status").asText()).isEqualTo("PUBLISHED");
        assertThat(p.path("live").asBoolean()).isTrue();

        p = act(admin, p, "UNPUBLISH");
        assertThat(p.path("status").asText()).isEqualTo("APPROVED");
        assertThat(p.path("live").asBoolean()).isFalse();
        p = act(admin, p, "ARCHIVE");
        p = act(admin, p, "RESTORE");
        assertThat(p.path("status").asText()).isEqualTo("DRAFT");
        assertThat(audit.findAll()).filteredOn(e -> e.getAction() == AuditAction.CONTENT_STATUS_CHANGED)
                .extracting(e -> e.getDetail()).contains("PUBLISH: APPROVED → PUBLISHED");
    }

    // TC-5.2-03
    @Test
    void refusesToPublishUntilEveryRuleIsMet() throws Exception {
        long noAlt = asset(jdbc, null);
        long stock = asset(jdbc, "Stock crowd", true);
        Map<String, Object> incomplete = project("incomplete", noAlt);
        incomplete.put("images", List.of(Map.of("assetId", stock)));
        incomplete.put("permission", Map.of("givenBy", "Someone"));
        JsonNode p = create(incomplete);
        p = act(staff, p, "SUBMIT");
        p = act(admin, p, "APPROVE");
        send(admin, post(URL + "/" + p.path("id").asLong() + "/actions"),
                Map.of("action", "PUBLISH", "version", p.path("version").asLong()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("coverAssetId", "images", "permission")));
        assertThat(p.path("publishProblems").size()).isEqualTo(3);

        JsonNode placeholder = create(project("placeholder-project", cover));
        jdbc.update("UPDATE projects SET placeholder = TRUE WHERE id = ?", placeholder.path("id").asLong());
        entityManager.clear(); // the test transaction still holds the project as loaded before the SQL change
        placeholder = body(mockMvc.perform(get(URL + "/" + placeholder.path("id").asLong()).session(admin)));
        placeholder = act(staff, placeholder, "SUBMIT");
        placeholder = act(admin, placeholder, "APPROVE");
        send(admin, post(URL + "/" + placeholder.path("id").asLong() + "/actions"),
                Map.of("action", "PUBLISH", "version", placeholder.path("version").asLong()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].message", hasItem(containsString("placeholder"))));
    }

    // TC-5.2-04
    @Test
    void editsToALiveProjectStayPrivateUntilPublished() throws Exception {
        JsonNode p = published(project("revisions", cover));
        Map<String, Object> changed = project("revisions", cover);
        changed.put("title", "A New Title");
        changed.put("version", p.path("version").asLong());
        p = body(send(staff, put(URL + "/" + p.path("id").asLong()), changed).andExpect(status().isOk()));
        assertThat(p.path("status").asText()).isEqualTo("DRAFT");
        assertThat(p.path("live").asBoolean()).isTrue();
        assertThat(p.path("hasUnpublishedChanges").asBoolean()).isTrue();
        mockMvc.perform(get("/api/v1/projects/revisions")).andExpect(jsonPath("$.respBody[0].title").value("Sample Launch revisions"));

        changed.put("slug", "a-new-address");
        changed.put("version", p.path("version").asLong());
        send(staff, put(URL + "/" + p.path("id").asLong()), changed)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("slug"));

        p = act(staff, p, "SUBMIT");
        p = act(admin, p, "APPROVE");
        act(admin, p, "PUBLISH");
        mockMvc.perform(get("/api/v1/projects/revisions")).andExpect(jsonPath("$.respBody[0].title").value("A New Title"));
    }

    // TC-5.2-05
    @Test
    void theSecondOfTwoEditsFromTheSameVersionIsRefused() throws Exception {
        JsonNode p = create(project("conflict", cover));
        Map<String, Object> edit = project("conflict", cover);
        edit.put("version", p.path("version").asLong());
        send(staff, put(URL + "/" + p.path("id").asLong()), edit).andExpect(status().isOk());
        send(admin, put(URL + "/" + p.path("id").asLong()), edit)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].code").value("RES_412"));
    }

    // TC-5.2-06
    @Test
    void manualOrderDrivesThePublicListAndPreviousNext() throws Exception {
        JsonNode a = published(project("project-a", cover));
        JsonNode b = published(project("project-b", cover));
        JsonNode draft = create(project("project-draft", cover));
        send(staff, put(URL + "/order"), Map.of("ids", List.of(b.path("id").asLong()))).andExpect(status().isForbidden());
        send(admin, put(URL + "/order"), Map.of("ids", List.of(b.path("id").asLong(), b.path("id").asLong())))
                .andExpect(status().isBadRequest());
        send(admin, put(URL + "/order"), Map.of("ids", List.of(b.path("id").asLong(), draft.path("id").asLong(),
                a.path("id").asLong()))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/projects"))
                .andExpect(jsonPath("$.respBody[*].slug", org.hamcrest.Matchers.contains("project-b", "project-a")));
        mockMvc.perform(get("/api/v1/projects/project-b"))
                .andExpect(jsonPath("$.respBody[0].next.slug").value("project-a"))
                .andExpect(jsonPath("$.respBody[0].previous").doesNotExist());
    }

    // TC-5.2-11
    @Test
    void onlyAdminDeletesAndOnlyWhatIsOffline() throws Exception {
        JsonNode p = published(project("to-delete", cover));
        String path = URL + "/" + p.path("id").asLong();
        mockMvc.perform(withCsrf(mockMvc, json, staff, delete(path))).andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(mockMvc, json, admin, delete(path)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("Unpublish this project before deleting it."));
        act(admin, p, "UNPUBLISH");
        mockMvc.perform(withCsrf(mockMvc, json, admin, delete(path))).andExpect(status().isOk());
        mockMvc.perform(get(path).session(admin)).andExpect(status().isNotFound());
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.CONTENT_DELETED);
    }

    @Test
    void listsWithFilters() throws Exception {
        published(project("listed-live", cover));
        create(project("listed-draft", cover));
        mockMvc.perform(get(URL).session(staff).param("status", "DRAFT"))
                .andExpect(jsonPath("$.respBody[*].slug", org.hamcrest.Matchers.contains("listed-draft")));
        mockMvc.perform(get(URL).session(staff))
                .andExpect(jsonPath("$.respBody[*].slug", containsInAnyOrder("listed-live", "listed-draft")));
    }
}
