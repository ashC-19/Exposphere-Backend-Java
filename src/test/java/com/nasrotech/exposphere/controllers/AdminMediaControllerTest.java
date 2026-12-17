package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static com.nasrotech.exposphere.support.AdminTestSupport.signedIn;
import static com.nasrotech.exposphere.support.AdminTestSupport.withCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.repositories.AuditLogRepository;
import com.nasrotech.exposphere.support.TestImages;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Sub-module 5.1: media upload, library, serving and deletion (TC-5.1-02 to 09). Database changes roll back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class AdminMediaControllerTest {

    static final String URL = "/api/v1/admin/media";
    static final Path MEDIA_DIR = createDir();

    private static Path createDir() {
        try {
            return Files.createTempDirectory("exposphere-media-test");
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

    private AdminUser staff;
    private MockHttpSession session;

    @BeforeEach
    void setUp() throws Exception {
        staff = createUser(users, encoder, AdminRole.STAFF);
        session = signedIn(mockMvc, json, staff);
    }

    private long filesInStorage() throws IOException {
        try (Stream<Path> files = Files.list(MEDIA_DIR)) {
            return files.count();
        }
    }

    private MockMultipartHttpServletRequestBuilder upload(String name, byte[] bytes) throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart(URL);
        request.file(new MockMultipartFile("file", name, "image/jpeg", bytes));
        return (MockMultipartHttpServletRequestBuilder) withCsrf(mockMvc, json, session, request);
    }

    private JsonNode uploaded(byte[] bytes) throws Exception {
        String body = mockMvc.perform(upload("photo.jpg", bytes)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).path("respBody").get(0);
    }

    // TC-5.1-02
    @Test
    void storesValidImagesUnderRandomKeysAndAuditsThem() throws Exception {
        long before = filesInStorage();
        mockMvc.perform(upload("Mumbai Client Gala.JPG", TestImages.jpeg(1600, 900)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.respBody[0].id").isNumber())
                .andExpect(jsonPath("$.respBody[0].key").value(matchesPattern("^[0-9a-f]{32}\\.jpg$")))
                .andExpect(jsonPath("$.respBody[0].url").value(matchesPattern("^/media/[0-9a-f]{32}\\.jpg$")))
                .andExpect(jsonPath("$.respBody[0].contentType").value("image/jpeg"))
                .andExpect(jsonPath("$.respBody[0].width").value(1600))
                .andExpect(jsonPath("$.respBody[0].height").value(900))
                .andExpect(jsonPath("$.respBody[0].originalName").value("Mumbai Client Gala.JPG"))
                .andExpect(jsonPath("$.respBody[0].uploadedBy").value(staff.getDisplayName()));
        uploaded(TestImages.png(1300, 1300));
        JsonNode webp = uploaded(TestImages.webpLossless(2400, 1600));
        assertThat(webp.path("key").asText()).endsWith(".webp");
        assertThat(filesInStorage()).isEqualTo(before + 3);
        assertThat(audit.findAll()).filteredOn(e -> e.getAction() == AuditAction.MEDIA_UPLOADED).hasSize(3)
                .allSatisfy(e -> assertThat(String.valueOf(e.getDetail())).doesNotContain("Mumbai"));
    }

    // TC-5.1-03
    @Test
    void refusesBadFilesWithoutWritingAnything() throws Exception {
        long before = filesInStorage();
        Map<String, byte[]> bad = Map.of(
                "logo.svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(),
                "anim.gif", TestImages.gif(1600, 900),
                "page.jpg", "<html><script>alert(1)</script></html>".getBytes(),
                "broken.jpg", java.util.Arrays.copyOf(TestImages.jpeg(1600, 900), 300),
                "tiny.jpg", TestImages.jpeg(800, 600),
                "giant.webp", TestImages.webpLossless(9000, 3000));
        for (var entry : bad.entrySet()) {
            mockMvc.perform(upload(entry.getKey(), entry.getValue()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("file"))
                    .andExpect(jsonPath("$.errors[0].message").isString());
        }
        byte[] huge = new byte[20 * 1024 * 1024 + 1];
        System.arraycopy(TestImages.jpeg(1600, 900), 0, huge, 0, 100);
        mockMvc.perform(upload("huge.jpg", huge))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("The file is larger than 20 MB."));
        mockMvc.perform(withCsrf(mockMvc, json, session, multipart(URL)))
                .andExpect(status().isBadRequest());
        assertThat(filesInStorage()).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_assets", Integer.class)).isZero();
    }

    // TC-5.1-04
    @Test
    void storedFilesHaveNoCameraOrLocationData() throws Exception {
        JsonNode asset = uploaded(TestImages.jpegWithExif(1600, 900, 1));
        byte[] stored = Files.readAllBytes(MEDIA_DIR.resolve(asset.path("key").asText()));
        assertThat(TestImages.contains(stored, TestImages.GPS_MARKER)).isFalse();
        mockMvc.perform(upload("phone.webp", TestImages.webpExtended(1600, 900, true)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value(org.hamcrest.Matchers.containsString("Export it as JPEG")));
    }

    // TC-5.1-05
    @Test
    void uploadNeedsASessionAndTheCsrfToken() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", TestImages.jpeg(1600, 900));
        MockHttpSession anonymous = new MockHttpSession(); // has a CSRF token, but nobody signed in
        mockMvc.perform(withCsrf(mockMvc, json, anonymous, multipart(URL).file(file))).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart(URL).file(file).session(session)).andExpect(status().isForbidden());
        AdminUser admin = createUser(users, encoder, AdminRole.ADMIN);
        session = signedIn(mockMvc, json, admin);
        uploaded(TestImages.jpeg(1600, 900));
    }

    // TC-5.1-06
    @Test
    void servesPublishedImagesToEveryoneAndOthersOnlyToStaff() throws Exception {
        JsonNode asset = uploaded(TestImages.jpeg(1600, 900));
        String path = asset.path("url").asText();

        mockMvc.perform(get(path)).andExpect(status().isNotFound()); // not used by anything published
        mockMvc.perform(get(path).session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "private, no-store"));

        jdbc.update("INSERT INTO gallery_items (asset_id, status) VALUES (?, 'PUBLISHED')", asset.path("id").asLong());
        mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", "inline"))
                .andExpect(header().string("Cache-Control", "public, max-age=604800"))
                .andExpect(content().bytes(Files.readAllBytes(MEDIA_DIR.resolve(asset.path("key").asText()))));
        mockMvc.perform(get("/media/0123456789abcdef0123456789abcdef.jpg")).andExpect(status().isNotFound());
    }

    // TC-5.1-07
    @Test
    void neverReadsOutsideTheMediaFolder() throws Exception {
        Files.writeString(MEDIA_DIR.getParent().resolve("outside-secret.txt"), "secret");
        for (String key : new String[] {"..%2Foutside-secret.txt", "..%5Coutside-secret.txt", "%2e%2e%2foutside-secret.txt",
                "outside-secret.txt", "abc.jpg", "0123456789ABCDEF0123456789ABCDEF.jpg"}) {
            // 404, or 400 where Spring's firewall stops encoded separators first: never the file
            int code = mockMvc.perform(get("/media/" + key).session(session)).andReturn().getResponse().getStatus();
            assertThat(code).as(key).isIn(400, 404);
        }
    }

    // TC-5.1-08
    @Test
    void deletesUnusedImagesAndRefusesImagesInUse() throws Exception {
        JsonNode used = uploaded(TestImages.jpeg(1600, 900));
        JsonNode unused = uploaded(TestImages.jpeg(1600, 900));
        jdbc.update("INSERT INTO projects (title, slug, category, short_description, cover_asset_id) "
                + "VALUES ('Sample Launch Event', 'sample-launch-event', 'corporate-events', 'A sample.', ?)", used.path("id").asLong());

        mockMvc.perform(withCsrf(mockMvc, json, session, delete(URL + "/" + used.path("id").asLong())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].message").value(
                        "This image is in use by project \"Sample Launch Event\". Remove it there first."));
        assertThat(Files.exists(MEDIA_DIR.resolve(used.path("key").asText()))).isTrue();

        mockMvc.perform(withCsrf(mockMvc, json, session, delete(URL + "/" + unused.path("id").asLong())))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_assets WHERE id = ?", Integer.class,
                unused.path("id").asLong())).isZero();
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.MEDIA_DELETED);
        // The file goes only once the deletion is committed (a rolled-back delete keeps it).
        assertThat(Files.exists(MEDIA_DIR.resolve(unused.path("key").asText()))).isTrue();
    }

    @Test
    void theFileGoesWhenTheDeletionCommits() throws Exception {
        JsonNode asset = uploaded(TestImages.jpeg(1600, 900));
        org.springframework.test.context.transaction.TestTransaction.flagForCommit();
        org.springframework.test.context.transaction.TestTransaction.end(); // the upload is now committed
        try {
            org.springframework.test.context.transaction.TestTransaction.start();
            mockMvc.perform(withCsrf(mockMvc, json, session, delete(URL + "/" + asset.path("id").asLong())))
                    .andExpect(status().isOk());
            org.springframework.test.context.transaction.TestTransaction.flagForCommit();
            org.springframework.test.context.transaction.TestTransaction.end();
            assertThat(Files.exists(MEDIA_DIR.resolve(asset.path("key").asText()))).isFalse();
        } finally {
            // committed rows of this test: remove them again
            jdbc.update("DELETE FROM audit_log WHERE actor_user_id = ?", staff.getId());
            jdbc.update("DELETE FROM media_assets WHERE id = ?", asset.path("id").asLong());
            jdbc.update("DELETE FROM admin_users WHERE id = ?", staff.getId());
            org.springframework.test.context.transaction.TestTransaction.start();
        }
    }

    @Test
    void listsSearchesAndEditsTheLibrary() throws Exception {
        JsonNode asset = uploaded(TestImages.jpeg(1600, 900));
        long id = asset.path("id").asLong();
        mockMvc.perform(withCsrf(mockMvc, json, session, patch(URL + "/" + id)).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("altText", "Stage lit in gold for a product launch",
                                "caption", "Launch night", "credit", "Photo: Sample", "stock", true,
                                "version", asset.path("version").asLong()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].altText").value("Stage lit in gold for a product launch"))
                .andExpect(jsonPath("$.respBody[0].stock").value(true));
        mockMvc.perform(get(URL).session(session).param("q", "GOLD"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Elements", "1"))
                .andExpect(jsonPath("$.respBody[0].id").value(id));
        mockMvc.perform(withCsrf(mockMvc, json, session, patch(URL + "/" + id)).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("altText", "x".repeat(301), "version", 1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("altText"));
        mockMvc.perform(withCsrf(mockMvc, json, session, patch(URL + "/" + id)).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("altText", "Old version", "version", 0))))
                .andExpect(status().isConflict());
    }

    // TC-5.1-09
    @Test
    void logsNeitherFileNamesNorContents(CapturedOutput output) throws Exception {
        JsonNode asset = uploaded(TestImages.jpeg(1600, 900));
        mockMvc.perform(upload("Private Wedding Of Sample Person.jpg", TestImages.jpeg(1600, 900)));
        // Application log lines only (they start with a timestamp); MockMvc's own printouts are not logs.
        String logs = output.getAll().lines().filter(line -> line.matches("^\\d{4}-\\d{2}-\\d{2}T.*"))
                .collect(java.util.stream.Collectors.joining("\n"));
        assertThat(logs).contains("Media uploaded: asset " + asset.path("id").asLong());
        assertThat(logs).doesNotContain("Private Wedding", "photo.jpg", MEDIA_DIR.toString());
    }
}
