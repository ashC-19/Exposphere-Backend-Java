package com.nasrotech.exposphere.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.nasrotech.exposphere.ExposphereApplication;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * TC-4.1-12 as the owner runs it: the create-admin command starts the application without a web server and creates
 * the account. (Found in Batch 25: the unit test called the command directly and missed a start-up failure.)
 */
class CreateAdminStartupTest {

    @Test
    void startsWithoutAWebServerAndCreatesTheAccount() {
        String email = "startup-check@example.com";
        String[] args = {CreateAdminCommand.NAME, "--spring.profiles.active=test", "--email=" + email,
                "--name=Startup Check", "--role=STAFF", "--password-stdin"};
        try (ConfigurableApplicationContext context = ExposphereApplication.startForCommand(args)) {
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                String password = "Blue-Lantern-Harbour-62\nBlue-Lantern-Harbour-62\n";
                int code = context.getBean(CreateAdminCommand.class).run(args,
                        new StdinPasswordInput(new ByteArrayInputStream(password.getBytes(StandardCharsets.UTF_8))),
                        new PrintStream(out, true, StandardCharsets.UTF_8));
                assertThat(code).as(out.toString(StandardCharsets.UTF_8)).isZero();
                assertThat(context.getBean(AdminUserRepository.class).findByEmailIgnoreCase(email)).isPresent();
            } finally {
                jdbc.update("DELETE FROM audit_log WHERE actor_label = 'system:create-admin'");
                jdbc.update("DELETE FROM admin_users WHERE email = ?", email);
            }
        }
    }
}
