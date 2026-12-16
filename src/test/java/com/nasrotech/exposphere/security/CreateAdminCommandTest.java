package com.nasrotech.exposphere.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.repositories.AuditLogRepository;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** TC-4.1-12: the one-off command that creates the first ADMIN (and test accounts). */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CreateAdminCommandTest {

    static final String GOOD = "Blue-Lantern-Harbour-62";

    @Autowired private CreateAdminCommand command;
    @Autowired private AdminUserRepository users;
    @Autowired private AuditLogRepository audit;
    @Autowired private PasswordEncoder encoder;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    private int run(PasswordInput input, String... args) {
        return command.run(args, input, new PrintStream(out, true, StandardCharsets.UTF_8));
    }

    private static PasswordInput typed(String password) {
        return prompt -> password.toCharArray();
    }

    @Test
    void createsTheFirstAdminWithoutEchoingThePassword() {
        int code = run(typed(GOOD), "create-admin", "--email=Owner@Example.com", "--name=Site Owner");
        assertThat(code).isZero();
        AdminUser user = users.findByEmailIgnoreCase("owner@example.com").orElseThrow();
        assertThat(user.getRole()).isEqualTo(AdminRole.ADMIN);
        assertThat(user.getEmail()).isEqualTo("owner@example.com");
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.isMustChangePassword()).isFalse();
        assertThat(encoder.matches(GOOD, user.getPasswordHash())).isTrue();
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("Created ADMIN account").doesNotContain(GOOD);
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.USER_CREATED
                && "system:create-admin".equals(e.getActorLabel()));
    }

    @Test
    void canCreateAStaffAccount() {
        assertThat(run(typed(GOOD), "create-admin", "--email=staff@example.com", "--name=Staff", "--role=STAFF"))
                .isZero();
        assertThat(users.findByEmailIgnoreCase("staff@example.com").orElseThrow().getRole())
                .isEqualTo(AdminRole.STAFF);
    }

    @Test
    void refusesWeakPasswords() {
        int code = run(typed("password1234"), "create-admin", "--email=weak@example.com", "--name=Weak");
        assertThat(code).isEqualTo(1);
        assertThat(users.findByEmailIgnoreCase("weak@example.com")).isEmpty();
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("too common").doesNotContain("password1234");
    }

    @Test
    void refusesDuplicatesBadEmailsAndMissingArguments() {
        assertThat(run(typed(GOOD), "create-admin", "--email=dup@example.com", "--name=One")).isZero();
        assertThat(run(typed(GOOD), "create-admin", "--email=DUP@example.com", "--name=Two")).isEqualTo(1);
        assertThat(run(typed(GOOD), "create-admin", "--email=not-an-email", "--name=Bad")).isEqualTo(1);
        assertThat(run(typed(GOOD), "create-admin", "--name=No email")).isEqualTo(1);
        assertThat(run(typed(GOOD), "create-admin", "--email=role@example.com", "--name=R", "--role=OWNER"))
                .isEqualTo(1);
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("already exists").contains("Usage:");
    }

    @Test
    void refusesWhenNoPasswordCanBeRead() {
        assertThat(run(prompt -> null, "create-admin", "--email=nopw@example.com", "--name=X")).isEqualTo(1);
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("Run this command in a terminal");
    }
}
