package com.nasrotech.exposphere.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nasrotech.exposphere.serviceImpl.DevContentSeeder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * TC-5.2-12: the seed creates the placeholder catalogue (here the test database is allowed for this test only; files go
 * to a temporary folder; the database work rolls back). Shown publicly only with show-placeholders on.
 */
@SpringBootTest(properties = {"app.content.seed-databases=exposphere_test", "app.content.show-placeholders=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SeedDevContentRunTest {

    static Path mediaDir;

    @DynamicPropertySource
    static void media(DynamicPropertyRegistry registry) throws IOException {
        mediaDir = Files.createTempDirectory("seed-media");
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

    @Test
    void seedsThePlaceholderCatalogueOnce() throws Exception {
        jdbc.update("DELETE FROM project_live_assets");
        jdbc.update("DELETE FROM gallery_items");
        jdbc.update("DELETE FROM projects");
        assertThat(seeder.seed(Path.of("dev-seed"))).startsWith("Seeded 17 placeholder images, 9 projects and 14");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM projects WHERE placeholder AND live_snapshot IS NOT NULL",
                Integer.class)).isEqualTo(9);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_assets WHERE placeholder AND is_stock",
                Integer.class)).isEqualTo(17);
        try (Stream<Path> files = Files.list(mediaDir)) {
            assertThat(files.count()).isEqualTo(17);
        }
        mockMvc.perform(get("/api/v1/content/summary"))
                .andExpect(jsonPath("$.respBody[0].projects").value(9))
                .andExpect(jsonPath("$.respBody[0].galleryImages").value(14));
        mockMvc.perform(get("/api/v1/projects/sample-leadership-summit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].placeholder").value(true))
                .andExpect(jsonPath("$.respBody[0].related.length()").value(2));
        String key = jdbc.queryForObject("SELECT file_key FROM media_assets WHERE original_name = 'diyas.jpg'",
                String.class);
        mockMvc.perform(get("/media/" + key)).andExpect(status().isOk());

        assertThat(seeder.seed(Path.of("dev-seed"))).startsWith("Already seeded");
        assertThat(seeder.remove()).isEqualTo(14 + 9 + 17);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_assets WHERE placeholder", Integer.class)).isZero();
    }
}
