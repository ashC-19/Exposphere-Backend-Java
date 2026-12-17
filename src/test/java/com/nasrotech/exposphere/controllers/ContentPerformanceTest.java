package com.nasrotech.exposphere.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** TC-5.2-13: 200 live projects and 2,000 gallery images; each public list answers in under 200 ms. Rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ContentPerformanceTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void publicListsStayFastWithALargeCatalogue() throws Exception {
        jdbc.update("""
                INSERT INTO media_assets (file_key, content_type, bytes, width, height, alt_text)
                SELECT md5(g::text) || '.jpg', 'image/jpeg', 1000, 1600, 900, 'Image ' || g FROM generate_series(1, 2200) g
                """);
        jdbc.update("""
                INSERT INTO projects (title, slug, category, short_description, status, position, live_snapshot, live_since)
                SELECT 'Project ' || g, 'perf-project-' || g, 'corporate-events', 'Short.', 'PUBLISHED', g,
                       jsonb_build_object('title', 'Project ' || g, 'slug', 'perf-project-' || g,
                           'category', 'corporate-events', 'shortDescription', 'Short.'), now()
                FROM generate_series(1, 200) g
                """);
        jdbc.update("""
                INSERT INTO gallery_items (asset_id, status, position)
                SELECT id, 'PUBLISHED', id FROM media_assets ORDER BY id LIMIT 2000
                """);
        for (String path : new String[] {"/api/v1/projects", "/api/v1/gallery", "/api/v1/content/summary"}) {
            mockMvc.perform(get(path)).andExpect(status().isOk()); // warm up
            long start = System.nanoTime();
            mockMvc.perform(get(path)).andExpect(status().isOk());
            long millis = (System.nanoTime() - start) / 1_000_000;
            assertThat(millis).as(path).isLessThan(200);
        }
    }
}
