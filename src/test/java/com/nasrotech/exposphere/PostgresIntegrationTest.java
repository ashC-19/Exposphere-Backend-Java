package com.nasrotech.exposphere;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Sub-modules 1.3 / 3.1: the real local PostgreSQL test database (TC-1.3-03 to 07, TC-3.1-01, 07).
 * Every test runs on "exposphere_test" (profile "test"); the development database "exposphere" is never touched.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PostgresIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Environment env;

    @Autowired
    private MockMvc mockMvc;

    @Test // TC-1.3-03, TC-3.1-07
    void connectsToTheTestDatabaseNeverTheDevelopmentOne() {
        assertThat(jdbcTemplate.queryForObject("SELECT current_database()", String.class)).isEqualTo("exposphere_test");
        // The user is whatever is configured (exposphere_app recommended; postgres accepted locally for now)
        assertThat(jdbcTemplate.queryForObject("SELECT current_user", String.class))
                .isEqualTo(env.getProperty("spring.datasource.username"));
        // Owner decision 2026-12-16: app and tests on PostgreSQL 17, port 5433
        assertThat(jdbcTemplate.queryForObject("SHOW port", String.class)).isEqualTo("5433");
        assertThat(jdbcTemplate.queryForObject("SHOW server_version", String.class)).startsWith("17");
    }

    @Test // TC-1.3-04, TC-3.1-01, TC-4.1-01, TC-5.1-01
    void flywayAppliedEveryMigrationInOrder() {
        List<String> applied = jdbcTemplate.queryForList(
                "SELECT version || ':' || description FROM flyway_schema_history WHERE success ORDER BY installed_rank",
                String.class);
        assertThat(applied).containsExactly("1:baseline", "2:create enquiries", "3:create admin users and audit log",
                "4:enquiry workflow history and notes", "5:content and media", "6:content live versions", "7:enquiry context project");
    }

    @Test // TC-3.1-01, TC-4.1-01, TC-5.1-01
    void onlyTheExpectedTablesExist() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' ORDER BY table_name",
                String.class);
        assertThat(tables).containsExactly("admin_users", "audit_log", "enquiries", "enquiry_history", "enquiry_notes",
                "flyway_schema_history", "gallery_items", "media_assets", "project_images", "project_live_assets",
                "project_related", "project_services", "projects");
    }

    @Test // TC-3.1-07: enquiry tests roll back, so the table is empty outside a test transaction
    void testsLeaveNoEnquiriesBehind() {
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM enquiries", Integer.class)).isZero();
    }

    @Test // TC-1.3-06 (test profile)
    void hibernateOnlyValidates() {
        assertThat(env.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
    }

    @Test // TC-1.3-07 (PostgreSQL)
    void healthReportsDatabaseUp() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].status").value("UP"))
                .andExpect(jsonPath("$.respBody[0].database").value("UP"));
    }
}
