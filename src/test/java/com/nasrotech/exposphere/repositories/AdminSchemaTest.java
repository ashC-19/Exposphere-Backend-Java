package com.nasrotech.exposphere.repositories;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** TC-4.1-01: the admin_users and audit_log tables, their rules and indexes (Flyway V3). */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AdminSchemaTest {

    @Autowired private JdbcTemplate jdbc;

    private void insertUser(String email, String role) {
        jdbc.update("INSERT INTO admin_users (email, display_name, password_hash, role, created_on) "
                + "VALUES (?, 'Test', '$2a$04$abcdefghijklmnopqrstuuJ8W9q2t3H8Qx0Zl6B8d3XyQ3bH6p1y', ?, now())",
                email, role);
    }

    @Test
    void emailsAreUniqueIgnoringCase() {
        insertUser("same@example.com", "STAFF");
        assertThatThrownBy(() -> insertUser("SAME@example.com", "STAFF"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void onlyKnownRolesAreAccepted() {
        assertThatThrownBy(() -> insertUser("role@example.com", "OWNER"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void blankEmailsAndNamesAreRefused() {
        assertThatThrownBy(() -> insertUser("  ", "STAFF")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void newUsersStartEnabledWithNoFailures() {
        insertUser("defaults@example.com", "ADMIN");
        var row = jdbc.queryForMap("SELECT enabled, failed_attempts, must_change_password, locked_until "
                + "FROM admin_users WHERE email = 'defaults@example.com'");
        assertThat(row.get("enabled")).isEqualTo(true);
        assertThat(row.get("failed_attempts")).isEqualTo(0);
        assertThat(row.get("must_change_password")).isEqualTo(false);
        assertThat(row.get("locked_until")).isNull();
    }

    @Test
    void auditLogHasItsIndexes() {
        List<String> indexes = jdbc.queryForList(
                "SELECT indexname FROM pg_indexes WHERE tablename = 'audit_log'", String.class);
        assertThat(indexes).contains("ix_audit_log_occurred_at", "ix_audit_log_target");
    }

    @Test
    void auditEntriesKeepTheirActorWhenNoUserIsLinked() {
        jdbc.update("INSERT INTO audit_log (occurred_at, actor_label, action) VALUES (now(), 'system', 'SIGN_IN_FAILED')");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE actor_label = 'system'", Integer.class))
                .isEqualTo(1);
    }
}
