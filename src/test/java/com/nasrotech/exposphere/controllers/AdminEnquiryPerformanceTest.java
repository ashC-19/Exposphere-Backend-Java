package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static com.nasrotech.exposphere.support.AdminTestSupport.signedIn;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** TC-4.2-12: with 10,000 enquiries the admin list answers within 300 ms locally (indexed query). Rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminEnquiryPerformanceTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private AdminUserRepository users;
    @Autowired private PasswordEncoder encoder;

    @Test
    void listOfTenThousandEnquiriesIsFast() throws Exception {
        // One statement (the app's 2 s query timeout applies): unique valid references from the row number.
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder code = new StringBuilder("'EXP-2612-'");
        for (int k = 5; k >= 0; k--) {
            code.append(" || substr('").append(alphabet).append("', ((i / ").append((long) Math.pow(32, k))
                    .append(") % 32)::int + 1, 1)");
        }
        jdbc.update("INSERT INTO enquiries (reference, idempotency_key, enquiry_type, full_name, email, message, "
                + "consent_at, privacy_policy_version, created_on) SELECT " + code + ", gen_random_uuid(), "
                + "CASE WHEN i % 2 = 0 THEN 'EVENT' ELSE 'GENERAL' END, 'Person ' || i, 'person' || i || "
                + "'@example.com', 'Message ' || i, now(), 'test', now() - i * interval '1 minute' "
                + "FROM generate_series(0, 9999) AS i");
        jdbc.execute("ANALYZE enquiries");
        MockHttpSession session = signedIn(mockMvc, json, createUser(users, encoder, AdminRole.STAFF));

        mockMvc.perform(get("/api/v1/admin/enquiries").session(session)).andExpect(status().isOk()); // warm-up
        long fastest = Long.MAX_VALUE;
        for (int run = 0; run < 3; run++) {
            long start = System.nanoTime();
            mockMvc.perform(get("/api/v1/admin/enquiries").session(session).param("status", "NEW"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-Total-Elements", "10000"));
            fastest = Math.min(fastest, (System.nanoTime() - start) / 1_000_000);
        }
        assertThat(fastest).as("milliseconds for the first page of 10,000").isLessThan(300);

        long start = System.nanoTime();
        mockMvc.perform(get("/api/v1/admin/enquiries").session(session).param("q", "person9999"))
                .andExpect(status().isOk());
        assertThat((System.nanoTime() - start) / 1_000_000).as("milliseconds for a search").isLessThan(300);
    }
}
