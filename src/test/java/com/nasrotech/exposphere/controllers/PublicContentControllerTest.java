package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static com.nasrotech.exposphere.support.AdminTestSupport.signedIn;
import static com.nasrotech.exposphere.support.AdminTestSupport.withCsrf;
import static com.nasrotech.exposphere.support.ContentTestData.asset;
import static com.nasrotech.exposphere.support.ContentTestData.galleryItem;
import static com.nasrotech.exposphere.support.ContentTestData.keyOf;
import static com.nasrotech.exposphere.support.ContentTestData.project;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.service.MediaStorage;
import com.nasrotech.exposphere.serviceImpl.PreviewTokens;
import java.time.Instant;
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

/** Sub-module 5.2: the website's read APIs, previews and which images the public may load. Rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PublicContentControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private AdminUserRepository users;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PreviewTokens previews;
    @Autowired private MediaStorage storage;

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

    private JsonNode act(String base, JsonNode record, String action) throws Exception {
        MockHttpSession who = action.equals("SUBMIT") ? staff : admin;
        return body(send(who, post(base + "/" + record.path("id").asLong() + "/actions"),
                Map.of("action", action, "version", record.path("version").asLong())).andExpect(status().isOk()));
    }

    private JsonNode saved(Map<String, Object> body, String... actions) throws Exception {
        JsonNode p = body(send(staff, post("/api/v1/admin/projects"), body).andExpect(status().isCreated()));
        for (String action : actions) {
            p = act("/api/v1/admin/projects", p, action);
        }
        return p;
    }

    private JsonNode live(String slug) throws Exception {
        return saved(project(slug, cover), "SUBMIT", "APPROVE", "PUBLISH");
    }

    // TC-5.2-07
    @Test
    void onlyLiveRecordsReachTheWebsite() throws Exception {
        live("live-one");
        saved(project("draft-one", cover));
        saved(project("review-one", cover), "SUBMIT");
        JsonNode archived = live("archived-one");
        act("/api/v1/admin/projects", archived, "ARCHIVE");

        mockMvc.perform(get("/api/v1/projects"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "public, max-age=300"))
                .andExpect(jsonPath("$.respBody[*].slug", contains("live-one")))
                .andExpect(jsonPath("$.respBody[0].cover.alt").value("A stage lit in gold"))
                .andExpect(jsonPath("$.respBody[0].cover.width").value(1600))
                .andExpect(jsonPath("$.respBody[0].permission").doesNotExist())
                .andExpect(jsonPath("$.respBody[0].overview").doesNotExist());
        mockMvc.perform(get("/api/v1/projects/live-one"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].overview").value("First paragraph.\n\n- a point\n- another point"))
                .andExpect(jsonPath("$.respBody[0].services[0]").value("brand-activations"))
                .andExpect(jsonPath("$.respBody[0].images[0].alt").value("A stage lit in gold"))
                .andExpect(jsonPath("$.respBody[0].permission").doesNotExist());
        for (String slug : List.of("draft-one", "review-one", "archived-one", "nothing-here")) {
            mockMvc.perform(get("/api/v1/projects/" + slug)).andExpect(status().isNotFound());
        }
        mockMvc.perform(get("/api/v1/projects").param("category", "luxury-weddings"))
                .andExpect(jsonPath("$.respBody.length()").value(0));
    }

    // TC-5.2-08
    @Test
    void relatedProjectsAppearOnlyWhenLive() throws Exception {
        JsonNode other = live("other-live");
        JsonNode hidden = saved(project("other-draft", cover));
        Map<String, Object> main = project("main-project", cover);
        main.put("relatedProjectIds", List.of(other.path("id").asLong(), hidden.path("id").asLong()));
        saved(main, "SUBMIT", "APPROVE", "PUBLISH");
        mockMvc.perform(get("/api/v1/projects/main-project"))
                .andExpect(jsonPath("$.respBody[0].related[*].slug", contains("other-live")));
    }

    // TC-5.2-10
    @Test
    void summaryCountsOnlyLiveContent() throws Exception {
        live("counted");
        saved(project("not-counted", cover));
        JsonNode item = body(send(staff, post("/api/v1/admin/gallery"), galleryItem(asset(jdbc, "Lamps"))));
        act("/api/v1/admin/gallery", act("/api/v1/admin/gallery", act("/api/v1/admin/gallery", item, "SUBMIT"),
                "APPROVE"), "PUBLISH");
        body(send(staff, post("/api/v1/admin/gallery"), galleryItem(asset(jdbc, "Draft lamps"))));
        mockMvc.perform(get("/api/v1/content/summary"))
                .andExpect(jsonPath("$.respBody[0].projects").value(1))
                .andExpect(jsonPath("$.respBody[0].galleryImages").value(1));
    }

    // TC-5.2-09
    @Test
    void previewLinksShowTheDraftForAShortTime() throws Exception {
        JsonNode p = saved(project("preview-me", cover));
        String link = body(send(staff, post("/api/v1/admin/projects/" + p.path("id").asLong() + "/preview-link"), Map.of())
                .andExpect(status().isOk())).path("token").asText();

        mockMvc.perform(get("/api/v1/preview/projects/preview-me").param("token", link))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Robots-Tag", "noindex, nofollow"))
                .andExpect(jsonPath("$.respBody[0].title").value("Sample Launch preview-me"))
                .andExpect(jsonPath("$.respBody[0].cover.url").value(org.hamcrest.Matchers.endsWith("?preview=" + link)));

        String expired = previews.issue(p.path("id").asLong(), Instant.now().minusSeconds(1));
        JsonNode other = saved(project("someone-else", cover));
        String otherToken = previews.issue(other.path("id").asLong(), Instant.now().plusSeconds(600));
        String altered = link.substring(0, link.length() - 2) + (link.endsWith("AA") ? "BB" : "AA");
        for (String token : List.of(expired, otherToken, altered, "nonsense", "")) {
            mockMvc.perform(get("/api/v1/preview/projects/preview-me").param("token", token))
                    .andExpect(status().isNotFound());
        }

        // The draft's own images load with the token, and only with it.
        storage.save(keyOf(jdbc, cover), new byte[] {1, 2, 3});
        String image = "/media/" + keyOf(jdbc, cover);
        mockMvc.perform(get(image)).andExpect(status().isNotFound());
        mockMvc.perform(get(image).param("preview", link))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "private, no-store"));
        mockMvc.perform(get(image).param("preview", otherToken.replace("x", "y") + "z")).andExpect(status().isNotFound());
        storage.delete(keyOf(jdbc, cover));
    }

    @Test
    void liveImagesArePublicEvenAfterTheWorkingCopyChanges() throws Exception {
        storage.save(keyOf(jdbc, cover), new byte[] {1, 2, 3});
        JsonNode p = live("image-check");
        mockMvc.perform(get("/media/" + keyOf(jdbc, cover))).andExpect(status().isOk());
        long newCover = asset(jdbc, "Another view");
        Map<String, Object> edit = project("image-check", newCover);
        edit.put("version", p.path("version").asLong());
        send(staff, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                "/api/v1/admin/projects/" + p.path("id").asLong()), edit).andExpect(status().isOk());
        // still in the live version, so still public, and it cannot be deleted
        mockMvc.perform(get("/media/" + keyOf(jdbc, cover))).andExpect(status().isOk());
        mockMvc.perform(withCsrf(mockMvc, json, admin,
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/admin/media/" + cover)))
                .andExpect(status().isConflict());
        storage.delete(keyOf(jdbc, cover));
        assertThat(cover).isPositive();
    }
}
