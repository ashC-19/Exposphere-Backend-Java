package com.nasrotech.exposphere.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Sub-module 3.2: switched off, or the database is down (TC-3.2-08). */
class EnquiryUnavailableTest {

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @ActiveProfiles("test")
    class SwitchedOff {

        @Autowired
        MockMvc mockMvc;

        @Autowired
        ObjectMapper json;

        @Autowired
        EnquiryRepository repository;

        @Test // TC-3.2-08: off by default (X3-3)
        void enquiriesAreOffByDefault() throws Exception {
            String body = mockMvc.perform(post(EnquiryControllerTest.URL).contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(EnquiryControllerTest.body())))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.errors[0].code").value("ENQ_503"))
                    .andExpect(jsonPath("$.errors[0].message").value("Online enquiries are not available right now"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).doesNotContain("Exception", "enabled");
            assertThat(repository.count()).isZero();
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @ActiveProfiles("test")
    @TestPropertySource(properties = "app.enquiries.enabled=true")
    class DatabaseDown {

        @Autowired
        MockMvc mockMvc;

        @Autowired
        ObjectMapper json;

        @MockitoBean
        EnquiryRepository repository;

        @Test // TC-3.2-08
        void databaseDownGives503WithoutDetails() throws Exception {
            when(repository.findByIdempotencyKey(any()))
                    .thenThrow(new DataAccessResourceFailureException("Connection to db.internal:5433 refused"));
            String body = mockMvc.perform(post(EnquiryControllerTest.URL).contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(EnquiryControllerTest.body())))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.errors[0].code").value("GEN_503"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).doesNotContain("db.internal", "refused", "Exception");
        }
    }
}
