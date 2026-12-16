package com.nasrotech.exposphere.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.nasrotech.exposphere.support.TestAdminEndpoints;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * TC-4.1-05 / X4-1: every endpoint under /api/v1/admin, found by reading the application's own mappings, answers
 * 401 without a session. New admin endpoints are covered automatically.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestAdminEndpoints.class)
class AdminEndpointsProtectionTest {

    @Autowired private MockMvc mockMvc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;

    @Test
    void everyAdminEndpointNeedsASession() throws Exception {
        List<String> checked = new ArrayList<>();
        for (var info : mappings.getHandlerMethods().keySet()) {
            for (String pattern : info.getPatternValues()) {
                if (!pattern.startsWith("/api/v1/admin")) {
                    continue;
                }
                String path = pattern.replaceAll("\\{[^}]+}", "1");
                var methods = info.getMethodsCondition().getMethods().isEmpty()
                        ? List.of(RequestMethod.GET) : List.copyOf(info.getMethodsCondition().getMethods());
                for (RequestMethod method : methods) {
                    int status = mockMvc.perform(request(HttpMethod.valueOf(method.name()), path))
                            .andReturn().getResponse().getStatus();
                    // Changes without a CSRF token are refused before the session check (403); reads get 401.
                    assertThat(status).as(method + " " + path).isIn(401, 403);
                    checked.add(method + " " + path);
                }
            }
        }
        assertThat(checked).isNotEmpty();
    }
}
