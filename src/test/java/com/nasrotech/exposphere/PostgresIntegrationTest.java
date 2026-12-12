package com.nasrotech.exposphere;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Sub-module 1.3: the real local PostgreSQL (TC-1.3-03 to 07). Uses the default profile, so the
 * connection settings come from .env or the environment. Skipped when no database password is configured,
 * so the suite still runs on machines without PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIf("databaseCredentialsConfigured")
class PostgresIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Environment env;

    @Autowired
    private MockMvc mockMvc;

    static boolean databaseCredentialsConfigured() throws IOException {
        String fromEnv = System.getenv("DB_PASSWORD");
        if (fromEnv != null && !fromEnv.isBlank()) {
            return true;
        }
        Path dotEnv = Path.of(".env");
        return Files.exists(dotEnv) && Files.readAllLines(dotEnv).stream()
                .map(String::trim)
                .anyMatch(line -> line.startsWith("DB_PASSWORD=") && line.length() > "DB_PASSWORD=".length());
    }

    @Test // TC-1.3-03
    void connectsToTheLocalExposphereDatabase() {
        assertThat(jdbcTemplate.queryForObject("SELECT current_database()", String.class)).isEqualTo("exposphere");
        // The user is whatever is configured (exposphere_app recommended; postgres accepted locally for now)
        assertThat(jdbcTemplate.queryForObject("SELECT current_user", String.class))
                .isEqualTo(env.getProperty("spring.datasource.username"));
        assertThat(jdbcTemplate.queryForObject("SHOW port", String.class)).isEqualTo("5433");
    }

    @Test // TC-1.3-04
    void flywayAppliedTheBaseline() {
        List<String> applied = jdbcTemplate.queryForList(
                "SELECT version || ':' || description FROM flyway_schema_history WHERE success ORDER BY installed_rank",
                String.class);
        assertThat(applied).containsExactly("1:baseline");
    }

    @Test // TC-1.3-05
    void noBusinessTablesExist() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'", String.class);
        assertThat(tables).containsExactly("flyway_schema_history");
    }

    @Test // TC-1.3-06 (default profile)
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
