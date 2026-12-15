package com.nasrotech.exposphere.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Sub-module 3.3: honeypot, minimum fill time, per-address rate limit (TC-3.3-01, 03, 05, 07, 08). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.enquiries.enabled=true")
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class EnquirySpamProtectionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EnquiryRepository repository;

    @Autowired
    private ObjectMapper json;

    private ResultActions send(Map<String, Object> body, String address, String forwardedFor) throws Exception {
        body.put("idempotencyKey", UUID.randomUUID().toString());
        var request = post(EnquiryControllerTest.URL).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))
                .with(r -> {
                    r.setRemoteAddr(address);
                    return r;
                });
        if (forwardedFor != null) {
            request.header("X-Forwarded-For", forwardedFor);
        }
        return mockMvc.perform(request);
    }

    private static String address() {
        return "10.9." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250);
    }

    @Test // TC-3.3-01: looks accepted, nothing stored
    void honeypotFilledLooksAcceptedButIsDropped(CapturedOutput output) throws Exception {
        Map<String, Object> body = EnquiryControllerTest.body();
        body.put("website", "https://spam.example");
        send(body, "203.0.113.77", null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.respBody[0].reference").value(matchesPattern(EnquiryControllerTest.REFERENCE)))
                .andExpect(jsonPath("$.respBody[0].duplicate").value(false))
                .andExpect(jsonPath("$.message").value("Enquiry received"));
        assertThat(repository.count()).isZero();
        assertThat(output.getAll()).contains("Spam dropped (honeypot)").doesNotContain("203.0.113.77", "spam.example");
    }

    @Test // TC-3.3-07 (R-2): too fast → a message to try again, nothing stored
    void tooFastIsRefusedWithARetryMessage() throws Exception {
        Map<String, Object> body = EnquiryControllerTest.body();
        body.put("fillTimeMs", 2_999);
        send(body, address(), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("ENQ_400"))
                .andExpect(jsonPath("$.errors[0].message")
                        .value("Please take a moment to check your details, then send your enquiry again."));
        assertThat(repository.count()).isZero();
    }

    @Test // TC-3.3-07: missing fill time counts as too fast
    void missingFillTimeIsTreatedAsTooFast() throws Exception {
        Map<String, Object> body = EnquiryControllerTest.body();
        body.remove("fillTimeMs");
        send(body, address(), null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("ENQ_400"));
    }

    @Test // TC-3.3-07: 3 seconds or more is normal
    void threeSecondsIsAccepted() throws Exception {
        Map<String, Object> body = EnquiryControllerTest.body();
        body.put("fillTimeMs", 3_000);
        send(body, address(), null).andExpect(status().isCreated());
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test // TC-3.3-03, TC-3.3-05
    void sixthEnquiryFromOneAddressGets429(CapturedOutput output) throws Exception {
        String address = "203.0.113.9";
        for (int i = 0; i < 5; i++) {
            send(EnquiryControllerTest.body(), address, null).andExpect(status().isCreated());
        }
        send(EnquiryControllerTest.body(), address, null)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "600"))
                .andExpect(jsonPath("$.errors[0].code").value("REQ_429"))
                .andExpect(jsonPath("$.errors[0].message")
                        .value("You have sent several enquiries in a short time. Please try again in 10 minutes."));
        assertThat(repository.count()).isEqualTo(5);
        send(EnquiryControllerTest.body(), "198.51.100.20", null).andExpect(status().isCreated());
        assertThat(output.getAll()).contains("Enquiry rate limit reached").doesNotContain("203.0.113.9");
    }

    @Test // TC-3.3-08 (R-5): a forged X-Forwarded-For does not get round the limit
    void forwardedForHeaderCannotBypassTheLimit() throws Exception {
        String address = "203.0.113.10";
        for (int i = 0; i < 5; i++) {
            send(EnquiryControllerTest.body(), address, "192.0.2." + i).andExpect(status().isCreated());
        }
        send(EnquiryControllerTest.body(), address, "192.0.2.99").andExpect(status().isTooManyRequests());
    }

    @Test // TC-3.3-01/TC-3.2-06 order: invalid requests are not counted, so a person correcting mistakes is not blocked
    void validationErrorsDoNotCountTowardsTheLimit() throws Exception {
        String address = "203.0.113.11";
        Map<String, Object> bad = EnquiryControllerTest.body();
        bad.put("email", "nope");
        for (int i = 0; i < 8; i++) {
            send(bad, address, null).andExpect(status().isBadRequest());
        }
        send(EnquiryControllerTest.body(), address, null).andExpect(status().isCreated());
    }
}
