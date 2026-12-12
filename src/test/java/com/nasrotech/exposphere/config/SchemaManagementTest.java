package com.nasrotech.exposphere.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** Sub-module 1.3: Flyway owns the schema, Hibernate only validates (TC-1.3-06, local profile). */
@SpringBootTest
@ActiveProfiles("local")
class SchemaManagementTest {

    @Autowired
    private Environment env;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test // TC-1.3-06
    void hibernateOnlyValidatesTheSchema() {
        assertThat(env.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
    }

    @Test // Flyway runs in the local profile too, so migrations are exercised by every test run
    void flywayAppliedTheBaselineOnH2() {
        Integer applied = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM \"flyway_schema_history\" WHERE \"version\" = '1' AND \"success\" = TRUE",
                Integer.class);
        assertThat(applied).isEqualTo(1);
    }
}
