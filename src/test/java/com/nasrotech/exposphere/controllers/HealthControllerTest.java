package com.nasrotech.exposphere.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.config.CorrelationIdFilter;

/** Sub-modules 1.2/1.3: the public health endpoint (TC-1.2-01 to 05, 07; TC-1.3-07 on H2). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class HealthControllerTest {

    private static final String HEALTH = "/api/v1/health";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test // TC-1.2-01
    void healthRespondsWithJson() throws Exception {
        mockMvc.perform(get(HEALTH))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test // TC-1.2-02
    void healthUsesTheStandardEnvelope() throws Exception {
        mockMvc.perform(get(HEALTH))
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.respBody[0].status").value("UP"))
                .andExpect(jsonPath("$.respBody[0].database").value("UP"))
                .andExpect(jsonPath("$.errors").isEmpty())
                .andExpect(jsonPath("$.message").value("ExpoSphere API is running"));
    }

    @Test // TC-1.2-03
    void healthExposesNothingButItsStatus() throws Exception {
        String body = mockMvc.perform(get(HEALTH)).andReturn().getResponse().getContentAsString();

        JsonNode payload = objectMapper.readTree(body).at("/respBody/0");
        List<String> fields = new ArrayList<>();
        payload.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactly("status", "database");

        assertThat(body.toLowerCase())
                .doesNotContain("jdbc", "password", "postgres", "localhost", "spring", "java", "version", "host");
    }

    @Test // TC-1.2-04
    void healthCarriesACorrelationId() throws Exception {
        mockMvc.perform(get(HEALTH))
                .andExpect(header().exists(CorrelationIdFilter.HDR));
        mockMvc.perform(get(HEALTH).header(CorrelationIdFilter.HDR, "health-check-1"))
                .andExpect(header().string(CorrelationIdFilter.HDR, "health-check-1"));
    }

    @Test // TC-1.2-05 (guard)
    void postToHealthIsNotAllowed() throws Exception {
        mockMvc.perform(post(HEALTH))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.errors[0].code").value("REQ_003"));
    }

    @Test // TC-1.2-07
    void healthIsDocumentedUnderTheHealthTag() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/health'].get.tags[0]").value("Health"));
    }
}
