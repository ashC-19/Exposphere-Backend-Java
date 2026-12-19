package com.nasrotech.exposphere.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nasrotech.exposphere.serviceImpl.DevContentSeeder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** TC-5.2-12: the development seed refuses every database but the development one. */
@SpringBootTest
@ActiveProfiles("test")
class SeedDevContentCommandTest {

    @Autowired private DevContentSeeder seeder;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void refusesTheTestDatabase() {
        int before = jdbc.queryForObject("SELECT count(*) FROM projects", Integer.class);
        assertThatThrownBy(() -> seeder.seed(java.nio.file.Path.of("does-not-matter")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("exposphere_test")
                .hasMessageContaining("development database");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM projects", Integer.class)).isEqualTo(before);
    }

    // TC-D2-05: the start-up step for the free-plan demo follows the same rule
    @Test
    void startUpStepRefusesTheTestDatabase() {
        int before = jdbc.queryForObject("SELECT count(*) FROM media_assets", Integer.class);
        assertThatThrownBy(() -> seeder.ensureSampleContent(java.nio.file.Path.of("dev-seed")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("development database");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_assets", Integer.class)).isEqualTo(before);
    }
}
