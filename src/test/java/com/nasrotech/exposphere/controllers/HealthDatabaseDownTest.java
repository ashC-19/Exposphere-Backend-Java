package com.nasrotech.exposphere.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.nasrotech.exposphere.config.CorrelationIdFilter;

/** Sub-module 1.3: health when the database cannot be reached (TC-1.3-08, 09). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@ExtendWith(OutputCaptureExtension.class)
class HealthDatabaseDownTest {

    private static final String DB_ERROR =
            "Connection to db.internal:5433 refused for user exposphere_app password=hunter2";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test // TC-1.3-08
    void databaseDownReturns503WithoutDetails() throws Exception {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class)))
                .thenThrow(new DataAccessResourceFailureException(DB_ERROR));

        String body = mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("503"))
                .andExpect(jsonPath("$.respBody[0].status").value("DOWN"))
                .andExpect(jsonPath("$.respBody[0].database").value("DOWN"))
                .andExpect(jsonPath("$.message")
                        .value("ExpoSphere API is running but the database is unavailable"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("db.internal", "hunter2", "Exception", "refused", "SQL");
    }

    @Test // TC-1.3-09
    void databaseFailureIsLoggedWithoutSecrets(CapturedOutput output) throws Exception {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class)))
                .thenThrow(new DataAccessResourceFailureException(DB_ERROR));

        mockMvc.perform(get("/api/v1/health").header(CorrelationIdFilter.HDR, "corr-db-down-7"));

        assertThat(output.getAll())
                .containsPattern("WARN.*corr-db-down-7.*Database health check failed")
                .doesNotContain("hunter2", "db.internal");
    }
}
