package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.PASSWORD;
import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.repositories.AuditLogRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

/** TC-4.1-02 / 07 on a real server: cookie flags and a new session id at sign-in (MockMvc does not apply them). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class AuthCookieServerTest {

    @LocalServerPort private int port;
    @Autowired private ObjectMapper json;
    @Autowired private AdminUserRepository users;
    @Autowired private AuditLogRepository audit;
    @Autowired private PasswordEncoder encoder;

    private final HttpClient http = HttpClient.newHttpClient();
    private AdminUser user;

    @AfterEach
    void removeUser() {
        if (user != null) {
            audit.deleteAll(audit.findAll().stream().filter(e -> user.getId().equals(e.getActorUserId())).toList());
            users.deleteById(user.getId());
        }
    }

    @Test
    void sessionCookieIsHttpOnlyStrictAndRenewedAtSignIn(CapturedOutput output) throws Exception {
        int start = output.getAll().length();
        user = createUser(users, encoder, AdminRole.STAFF);

        HttpResponse<String> csrf = http.send(HttpRequest.newBuilder(uri("/api/v1/auth/csrf")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        String first = sessionCookie(csrf.headers().allValues("Set-Cookie"));
        assertThat(first).contains("HttpOnly").containsIgnoringCase("SameSite=Strict").contains("Path=/");
        String token = json.readTree(csrf.body()).at("/respBody/0/token").asText();

        HttpResponse<String> login = http.send(HttpRequest.newBuilder(uri("/api/v1/auth/login"))
                        .header("Content-Type", "application/json")
                        .header("X-CSRF-TOKEN", token)
                        .header("Cookie", nameValue(first))
                        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(
                                Map.of("email", user.getEmail(), "password", PASSWORD))))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).isEqualTo(200);
        String second = sessionCookie(login.headers().allValues("Set-Cookie"));
        assertThat(nameValue(second)).isNotEqualTo(nameValue(first));

        HttpResponse<String> me = http.send(HttpRequest.newBuilder(uri("/api/v1/auth/me"))
                        .header("Cookie", nameValue(second)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(me.headers().firstValue("Cache-Control").orElse("")).contains("no-store");

        String sessionId = nameValue(second).substring(nameValue(second).indexOf('=') + 1);
        assertThat(sessionId).hasSizeGreaterThan(16);
        assertThat(output.getAll().substring(start)).doesNotContain(sessionId, nameValue(first).substring(19));
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static String sessionCookie(List<String> setCookies) {
        return setCookies.stream().filter(c -> c.startsWith("EXPOSPHERE_SESSION=")).findFirst()
                .orElseThrow(() -> new AssertionError("No session cookie in " + setCookies));
    }

    private static String nameValue(String setCookie) {
        return setCookie.substring(0, setCookie.indexOf(';'));
    }
}
