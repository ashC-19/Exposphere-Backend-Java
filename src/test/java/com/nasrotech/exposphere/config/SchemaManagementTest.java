package com.nasrotech.exposphere.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

/**
 * Sub-modules 1.3 / 3.1: Flyway owns the schema, Hibernate only validates (TC-1.3-06); H2 is gone and
 * ModelMapper stays (TC-3.1-08, owner decision 2026-12-15).
 */
@SpringBootTest
@ActiveProfiles("test")
class SchemaManagementTest {

    @Autowired
    private Environment env;

    @Test // TC-1.3-06
    void hibernateOnlyValidatesTheSchema() {
        assertThat(env.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
    }

    @Test // TC-3.1-09: timestamps are written in UTC
    void hibernateWritesTimestampsInUtc() {
        assertThat(env.getProperty("spring.jpa.properties.hibernate.jdbc.time_zone")).isEqualTo("UTC");
    }

    @Test // TC-3.1-08
    void h2IsNoLongerOnTheClasspath() {
        assertThatThrownBy(() -> Class.forName("org.h2.Driver")).isInstanceOf(ClassNotFoundException.class);
    }

    @Test // TC-3.1-08: kept by owner decision
    void modelMapperIsStillAvailable() throws ClassNotFoundException {
        assertThat(Class.forName("org.modelmapper.ModelMapper")).isNotNull();
    }
}
