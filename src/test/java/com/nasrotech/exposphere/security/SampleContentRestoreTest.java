package com.nasrotech.exposphere.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nasrotech.exposphere.serviceImpl.DevContentSeeder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demo on Render's free plan (TC-D2-01..04): the file system is emptied at every restart, so the backend makes sure the
 * sample content is there after start-up: it seeds an empty database, and otherwise re-creates missing sample photos
 * under their existing keys. Test database allowed for this test only; files in a temporary folder; rows roll back.
 */
@SpringBootTest(properties = {"app.content.seed-databases=exposphere_test", "app.content.show-placeholders=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SampleContentRestoreTest {

    static Path mediaDir;

    @DynamicPropertySource
    static void media(DynamicPropertyRegistry registry) throws IOException {
        mediaDir = Files.createTempDirectory("restore-media");
        registry.add("app.media.dir", () -> mediaDir.toString());
    }

    @AfterAll
    static void cleanUp() throws IOException {
        try (Stream<Path> files = Files.walk(mediaDir)) {
            files.sorted((a, b) -> b.compareTo(a)).forEach(p -> p.toFile().delete());
        }
    }

    @Autowired private DevContentSeeder seeder;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mockMvc;

    private static Set<String> storedFiles() throws IOException {
        try (Stream<Path> files = Files.list(mediaDir)) {
            return files.map(p -> p.getFileName().toString()).filter(n -> !n.endsWith(".part"))
                    .collect(Collectors.toSet());
        }
    }

    private static void emptyMediaFolder() throws IOException {
        try (Stream<Path> files = Files.list(mediaDir)) {
            for (Path p : files.toList()) {
                Files.delete(p);
            }
        }
    }

    /** The folder is shared by both tests and files are not rolled back with the rows. */
    @org.junit.jupiter.api.BeforeEach
    void startWithAnEmptyMediaFolder() throws IOException {
        emptyMediaFolder();
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    @Test
    void seedsAnEmptyDatabaseThenRestoresMissingPhotosUnderTheSameKeys() throws Exception {
        jdbc.update("DELETE FROM project_live_assets");
        jdbc.update("DELETE FROM gallery_items");
        jdbc.update("DELETE FROM projects");

        // TC-D2-01: nothing there yet → the normal seed
        assertThat(seeder.ensureSampleContent(Path.of("dev-seed"))).startsWith("Seeded 17 placeholder images, 9 projects");
        Set<String> keys = Set.copyOf(jdbc.queryForList(
                "SELECT file_key FROM media_assets WHERE placeholder AND created_by = 'seed-dev-content'", String.class));
        assertThat(keys).hasSize(17);
        assertThat(storedFiles()).isEqualTo(keys);
        int assets = count("SELECT count(*) FROM media_assets");
        int projects = count("SELECT count(*) FROM projects");
        int galleryItems = count("SELECT count(*) FROM gallery_items");

        // TC-D2-02: a restart on the free plan empties the media folder → every sample photo comes back, same keys
        emptyMediaFolder();
        assertThat(seeder.ensureSampleContent(Path.of("dev-seed")))
                .isEqualTo("Sample content present: 17 missing sample photos restored.");
        assertThat(storedFiles()).isEqualTo(keys);
        assertThat(count("SELECT count(*) FROM media_assets")).isEqualTo(assets);
        assertThat(count("SELECT count(*) FROM projects")).isEqualTo(projects);
        assertThat(count("SELECT count(*) FROM gallery_items")).isEqualTo(galleryItems);
        String diyas = jdbc.queryForObject("SELECT file_key FROM media_assets WHERE original_name = 'diyas.jpg'",
                String.class);
        mockMvc.perform(get("/media/" + diyas)).andExpect(status().isOk());

        // TC-D2-03: files present → nothing to do
        assertThat(seeder.ensureSampleContent(Path.of("dev-seed")))
                .isEqualTo("Sample content present: 0 missing sample photos restored.");
        assertThat(storedFiles()).isEqualTo(keys);

        // TC-D2-04: an uploaded file is never re-created from the seed; a sample row naming a file outside the seed
        // folder is skipped
        List<String> two = jdbc.queryForList(
                "SELECT file_key FROM media_assets WHERE created_by = 'seed-dev-content' ORDER BY id LIMIT 2",
                String.class);
        jdbc.update("UPDATE media_assets SET created_by = 'someone@example.com' WHERE file_key = ?", two.get(0));
        jdbc.update("UPDATE media_assets SET original_name = '../../pom.xml' WHERE file_key = ?", two.get(1));
        emptyMediaFolder();
        assertThat(seeder.ensureSampleContent(Path.of("dev-seed")))
                .isEqualTo("Sample content present: 15 missing sample photos restored, 1 could not be restored.");
        assertThat(storedFiles()).hasSize(15).doesNotContain(two.get(0), two.get(1));
        try (Stream<Path> files = Files.list(mediaDir.getParent())) {
            assertThat(files.map(p -> p.getFileName().toString())).doesNotContain(two.get(1));
        }
    }

    // TC-D2-08: photos prepared while the image was built are copied, not processed again (0.1 CPU on the free plan)
    @Test
    void restoresFromPreparedPhotosWhenTheImageHasThem(@org.junit.jupiter.api.io.TempDir Path seed) throws Exception {
        jdbc.update("DELETE FROM project_live_assets");
        jdbc.update("DELETE FROM gallery_items");
        jdbc.update("DELETE FROM projects");
        Files.createDirectories(seed.resolve("images"));
        Files.createDirectories(seed.resolve("processed"));
        Files.copy(Path.of("dev-seed/seed-content.json"), seed.resolve("seed-content.json"));
        try (Stream<Path> images = Files.list(Path.of("dev-seed/images"))) {
            for (Path image : images.toList()) {
                Files.copy(image, seed.resolve("images").resolve(image.getFileName()));
            }
        }
        assertThat(seeder.ensureSampleContent(seed)).startsWith("Seeded 17 placeholder images");
        byte[] prepared = "prepared-at-build-time".getBytes();
        Files.write(seed.resolve("processed").resolve("diyas.jpg"), prepared);
        emptyMediaFolder();

        assertThat(seeder.ensureSampleContent(seed)).isEqualTo("Sample content present: 17 missing sample photos restored.");
        String diyas = jdbc.queryForObject("SELECT file_key FROM media_assets WHERE original_name = 'diyas.jpg'",
                String.class);
        assertThat(Files.readAllBytes(mediaDir.resolve(diyas))).isEqualTo(prepared);
    }
}
