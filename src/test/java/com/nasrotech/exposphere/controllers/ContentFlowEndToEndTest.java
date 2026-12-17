package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static com.nasrotech.exposphere.support.AdminTestSupport.signedIn;
import static com.nasrotech.exposphere.support.AdminTestSupport.withCsrf;
import static com.nasrotech.exposphere.support.ContentTestData.galleryItem;
import static com.nasrotech.exposphere.support.ContentTestData.project;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.entities.AuditLogEntry;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.repositories.AuditLogRepository;
import com.nasrotech.exposphere.support.TestImages;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * TC-5.7-01: the whole Phase 5 content flow through the real APIs, in order. STAFF uploads photos and creates a
 * project, previews and submits it; STAFF cannot publish; ADMIN approves and publishes. The project then reaches the
 * public API the website reads (Our Work list, its service pages, homepage featured list, its images); a visitor
 * enquires from it and staff see where the enquiry came from. A gallery image linked to it is published too. ADMIN
 * unpublishes the project and it disappears everywhere. Every step leaves an audit entry. Rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"app.enquiries.enabled=true", "app.enquiries.privacy-policy-version=2026-12-test"})
@Transactional
class ContentFlowEndToEndTest {

    private static final Path MEDIA_DIR = createDir();

    private static Path createDir() {
        try {
            return Files.createTempDirectory("exposphere-flow-test");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void mediaDir(DynamicPropertyRegistry registry) {
        registry.add("app.media.dir", MEDIA_DIR::toString);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private AdminUserRepository users;
    @Autowired private AuditLogRepository audit;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JdbcTemplate jdbc;

    private MockHttpSession staff;
    private MockHttpSession admin;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("DELETE FROM project_live_assets");
        jdbc.update("DELETE FROM gallery_items");
        jdbc.update("DELETE FROM projects");
        staff = signedIn(mockMvc, json, createUser(users, encoder, AdminRole.STAFF));
        admin = signedIn(mockMvc, json, createUser(users, encoder, AdminRole.ADMIN));
    }

    private ResultActions send(MockHttpSession who, MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mockMvc.perform(withCsrf(mockMvc, json, who, request).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private JsonNode first(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).path("respBody").get(0);
    }

    private JsonNode all(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).path("respBody");
    }

    private JsonNode upload(String altText, byte[] bytes) throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/v1/admin/media");
        request.file(new MockMultipartFile("file", "photo.jpg", "image/jpeg", bytes));
        JsonNode asset = first(mockMvc.perform(withCsrf(mockMvc, json, staff, request)).andExpect(status().isCreated()));
        return first(send(staff, patch("/api/v1/admin/media/" + asset.path("id").asLong()),
                Map.of("altText", altText, "credit", "Test Photographer", "version", asset.path("version").asLong()))
                .andExpect(status().isOk()));
    }

    private JsonNode act(MockHttpSession who, String base, JsonNode item, String action) throws Exception {
        return first(send(who, post(base + "/" + item.path("id").asLong() + "/actions"),
                Map.of("action", action, "version", item.path("version").asLong())).andExpect(status().isOk()));
    }

    @Test
    void projectGoesFromUploadToTheWebsiteAndAnEnquiryThenOfflineAgain() throws Exception {
        long auditBefore = audit.count();

        // 1. STAFF uploads two photos and creates a featured project with them.
        JsonNode cover = upload("Guests arriving at a lit stage", TestImages.jpeg(1600, 900));
        JsonNode photo = upload("Speaker on stage", TestImages.png(1300, 1600));
        Map<String, Object> body = project("flow-summit", cover.path("id").asLong());
        body.put("featured", true);
        body.put("images", List.of(Map.of("assetId", photo.path("id").asLong(), "caption", "Keynote")));
        String projects = "/api/v1/admin/projects";
        JsonNode p = first(send(staff, post(projects), body).andExpect(status().isCreated()));
        String coverUrl = "/media/" + cover.path("key").asText();
        mockMvc.perform(get(coverUrl)).andExpect(status().isNotFound()); // not public before publishing

        // 2. Preview with a signed link, then submit.
        String token = first(send(staff, post(projects + "/" + p.path("id").asLong() + "/preview-link"), Map.of())
                .andExpect(status().isOk())).path("token").asText();
        mockMvc.perform(get("/api/v1/preview/projects/flow-summit").param("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].title").value("Sample Launch flow-summit"));
        mockMvc.perform(get("/api/v1/projects/flow-summit")).andExpect(status().isNotFound());
        p = act(staff, projects, p, "SUBMIT");

        // 3. STAFF cannot publish; ADMIN approves (permission record present) and publishes.
        send(staff, post(projects + "/" + p.path("id").asLong() + "/actions"),
                Map.of("action", "PUBLISH", "version", p.path("version").asLong())).andExpect(status().isForbidden());
        p = act(admin, projects, p, "APPROVE");
        p = act(admin, projects, p, "PUBLISH");
        assertThat(p.path("live").asBoolean()).isTrue();

        // 4. What the website reads: Our Work, both service pages, the homepage's featured list, the images.
        mockMvc.perform(get("/api/v1/projects"))
                .andExpect(jsonPath("$.respBody[0].slug").value("flow-summit"));
        for (String service : List.of("corporate-events", "brand-activations")) {
            mockMvc.perform(get("/api/v1/projects").param("service", service))
                    .andExpect(jsonPath("$.respBody[0].slug").value("flow-summit"));
        }
        mockMvc.perform(get("/api/v1/projects").param("featured", "true"))
                .andExpect(jsonPath("$.respBody[0].featured").value(true));
        mockMvc.perform(get("/api/v1/projects/flow-summit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].images[0].caption").value("Keynote"));
        mockMvc.perform(get(coverUrl)).andExpect(status().isOk());

        // 5. A gallery image linked to it goes through the same workflow.
        JsonNode galleryPhoto = upload("Dancers under coloured lights", TestImages.jpeg(1800, 1200));
        Map<String, Object> item = galleryItem(galleryPhoto.path("id").asLong());
        item.put("projectId", p.path("id").asLong());
        String gallery = "/api/v1/admin/gallery";
        JsonNode g = first(send(staff, post(gallery), item).andExpect(status().isCreated()));
        g = act(staff, gallery, g, "SUBMIT");
        g = act(admin, gallery, g, "APPROVE");
        act(admin, gallery, g, "PUBLISH");
        mockMvc.perform(get("/api/v1/gallery"))
                .andExpect(jsonPath("$.respBody[0].image.alt").value("Dancers under coloured lights"))
                .andExpect(jsonPath("$.respBody[0].credit").value("Test Photographer"))
                .andExpect(jsonPath("$.respBody[0].project.slug").value("flow-summit"));

        // 6. A visitor enquires from the case study; staff see where it came from.
        Map<String, Object> form = EnquiryControllerTest.body();
        form.put("contextProject", "flow-summit");
        String created = mockMvc.perform(post("/api/v1/enquiries").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(form)).with(r -> {
                            r.setRemoteAddr("10.57.1.1");
                            return r;
                        }))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String reference = json.readTree(created).path("respBody").get(0).path("reference").asText();
        mockMvc.perform(get("/api/v1/admin/enquiries/" + reference).session(staff))
                .andExpect(jsonPath("$.respBody[0].contextProject.slug").value("flow-summit"))
                .andExpect(jsonPath("$.respBody[0].contextProject.title").value("Sample Launch flow-summit"));

        // 7. ADMIN unpublishes: gone from every public read, its own images private again, the gallery link dropped.
        p = first(mockMvc.perform(get(projects + "/" + p.path("id").asLong()).session(admin)));
        act(admin, projects, p, "UNPUBLISH");
        mockMvc.perform(get("/api/v1/projects/flow-summit")).andExpect(status().isNotFound());
        assertThat(all(mockMvc.perform(get("/api/v1/projects"))).size()).isZero();
        assertThat(all(mockMvc.perform(get("/api/v1/projects").param("service", "corporate-events"))).size()).isZero();
        mockMvc.perform(get(coverUrl)).andExpect(status().isNotFound());
        mockMvc.perform(get("/media/" + photo.path("key").asText())).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/gallery"))
                .andExpect(jsonPath("$.respBody[0].image.alt").value("Dancers under coloured lights"))
                .andExpect(jsonPath("$.respBody[0].project").doesNotExist());

        // Audit: every change, in order, without personal data.
        List<AuditLogEntry> entries = audit.findAll().stream().skip(auditBefore).toList();
        assertThat(entries).extracting(AuditLogEntry::getAction).containsSubsequence(
                AuditAction.MEDIA_UPLOADED, AuditAction.MEDIA_UPDATED, AuditAction.CONTENT_CREATED,
                AuditAction.CONTENT_PREVIEW_LINK, AuditAction.CONTENT_STATUS_CHANGED, AuditAction.CONTENT_STATUS_CHANGED,
                AuditAction.CONTENT_STATUS_CHANGED, AuditAction.CONTENT_CREATED, AuditAction.CONTENT_STATUS_CHANGED);
        assertThat(entries).filteredOn(e -> e.getAction() == AuditAction.CONTENT_STATUS_CHANGED)
                .extracting(AuditLogEntry::getDetail)
                .contains("SUBMIT: DRAFT → IN_REVIEW", "APPROVE: IN_REVIEW → APPROVED", "PUBLISH: APPROVED → PUBLISHED",
                        "UNPUBLISH: PUBLISHED → APPROVED");
        assertThat(entries).extracting(AuditLogEntry::getDetail)
                .noneMatch(d -> d != null && (d.contains("example.com") || d.contains(reference)));
    }
}
