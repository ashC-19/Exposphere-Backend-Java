package com.nasrotech.exposphere.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** 4.1: only the admin app may make credentialed calls to the sign-in and admin APIs; the public API is unchanged. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminCorsTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void adminAppMaySendCookiesToTheAdminApi() throws Exception {
        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "http://localhost:3001")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,x-csrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3001"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mockMvc.perform(options("/api/v1/admin/enquiries/EXP-2612-ABCDEF/status")
                        .header("Origin", "http://localhost:3001")
                        .header("Access-Control-Request-Method", "PATCH"))
                .andExpect(status().isOk());
    }

    @Test
    void publicWebsiteCannotCallTheAdminApi() throws Exception {
        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/auth/csrf").header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden());
    }

    @Test
    void publicApiStaysWithoutCredentials() throws Exception {
        mockMvc.perform(get("/api/v1/health").header("Origin", "http://localhost:3000"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
    }
}
