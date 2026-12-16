package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.PASSWORD;
import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static com.nasrotech.exposphere.support.AdminTestSupport.signInFrom;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** TC-4.1-04 (address limit): failed sign-ins per address are limited, reusing the Phase 3 limiter. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"app.security.sign-in-limit-per-ten-minutes=3"})
@DirtiesContext
@Transactional
class SignInRateLimitTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private AdminUserRepository users;
    @Autowired private PasswordEncoder encoder;

    @Test
    void tooManyFailuresFromOneAddressAreSlowedDown() throws Exception {
        AdminUser user = createUser(users, encoder, AdminRole.STAFF);
        for (int i = 0; i < 3; i++) {
            signInFrom(mockMvc, json, new MockHttpSession(), "nobody" + i + "@example.com", "Wrong-Password-12",
                    "10.20.30.40")
                    .andExpect(status().isUnauthorized());
        }
        signInFrom(mockMvc, json, new MockHttpSession(), user.getEmail(), PASSWORD, "10.20.30.40")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.errors[0].code").value("REQ_429"))
                .andExpect(jsonPath("$.errors[0].message").value(
                        org.hamcrest.Matchers.startsWith("Too many sign-in attempts from this network.")));
        // Another address is not affected.
        signInFrom(mockMvc, json, new MockHttpSession(), user.getEmail(), PASSWORD, "10.20.30.41")
                .andExpect(status().isOk());
    }
}
