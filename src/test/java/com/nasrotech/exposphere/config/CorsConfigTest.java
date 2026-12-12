package com.nasrotech.exposphere.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Sub-module 1.6: browsers may call the API only from the configured frontends (TC-1.6-01 to 05). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class CorsConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest // TC-1.6-01, 02
    @ValueSource(strings = {"http://localhost:3000", "http://localhost:3001"})
    void localFrontendsAreAllowedByDefault(String origin) throws Exception {
        mockMvc.perform(get("/api/v1/health").header("Origin", origin))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", origin));
    }

    @Test // TC-1.6-03
    void otherSitesAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/health").header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test // TC-1.6-04
    void preflightFromAnAllowedOriginSucceeds() throws Exception {
        mockMvc.perform(options("/api/v1/health")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
                .andExpect(header().exists("Access-Control-Allow-Methods"));
    }

    // Not @Configuration: a nested configuration class would replace the application setup for the MockMvc tests
    @EnableConfigurationProperties(AppProperties.class)
    @Import(WebConfig.class)
    static class CorsOnly {
    }

    @ParameterizedTest // TC-1.6-05
    @ValueSource(strings = {"*", "http://localhost:3000,*", "https://*.example.com"})
    void wildcardOriginsStopStartup(String origins) {
        new WebApplicationContextRunner()
                .withUserConfiguration(CorsOnly.class)
                .withPropertyValues("app.cors.allowed-origins=" + origins)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .rootCause()
                            .hasMessageContaining("CORS_ALLOWED_ORIGINS must list exact origins");
                });
    }

    @Test
    void exactOriginsStartNormally() {
        new WebApplicationContextRunner()
                .withUserConfiguration(CorsOnly.class)
                .withPropertyValues("app.cors.allowed-origins=https://www.exposphere.in")
                .run(context -> assertThat(context).hasNotFailed());
    }
}
