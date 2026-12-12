package com.nasrotech.exposphere.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** Sub-module 1.3: a missing database password stops startup with a clear message (TC-1.3-11). */
class DatabaseSettingsCheckTest {

    @Test
    void missingPasswordFailsWithAClearMessage() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.datasource.password", "${DB_PASSWORD}");

        assertThatThrownBy(() -> DatabaseSettingsCheck.verify(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DB_PASSWORD is not set")
                .hasMessageContaining(".env.example");
    }

    @Test
    void configuredPasswordPasses() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("DB_PASSWORD", "anything")
                .withProperty("spring.datasource.password", "${DB_PASSWORD}");

        assertThatCode(() -> DatabaseSettingsCheck.verify(env)).doesNotThrowAnyException();
    }

    @Test // TC-1.7-01 finding: .env copied from .env.example with DB_PASSWORD left empty
    void blankPasswordForPostgresFailsWithAClearMessage() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://localhost:5433/exposphere")
                .withProperty("DB_PASSWORD", "")
                .withProperty("spring.datasource.password", "${DB_PASSWORD}");

        assertThatThrownBy(() -> DatabaseSettingsCheck.verify(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DB_PASSWORD is not set");
    }

    @Test
    void emptyPasswordIsAllowedForTheInMemoryLocalProfile() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:h2:mem:exposphere")
                .withProperty("spring.datasource.password", "");

        assertThatCode(() -> DatabaseSettingsCheck.verify(env)).doesNotThrowAnyException();
    }
}
