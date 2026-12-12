package com.nasrotech.exposphere;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

/** Sub-module 1.2: real HTTP calls against a running server, so the servlet context path is applied (TC-1.2-06). */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("local")
class HealthEndpointServerTest {

    @Autowired
    private TestRestTemplate rest;

    @Test // TC-1.2-06
    void healthIsServedWithoutTheOldExpospherePrefix() {
        ResponseEntity<String> health = rest.getForEntity("/api/v1/health", String.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody()).contains("\"UP\"");

        ResponseEntity<String> oldUrl = rest.getForEntity("/exposphere/api/v1/health", String.class);
        assertThat(oldUrl.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(oldUrl.getBody()).contains("RES_404");
    }

    @Test // TC-1.2-07 (Swagger UI part)
    void swaggerUiIsReachableWithoutThePrefix() {
        ResponseEntity<String> ui = rest.getForEntity("/swagger-ui/index.html", String.class);
        assertThat(ui.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
