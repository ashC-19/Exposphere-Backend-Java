package com.nasrotech.exposphere.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.enums.EnquiryStatus;
import com.nasrotech.exposphere.enums.EnquiryType;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Sub-module 3.2: POST /api/v1/enquiries with enquiries switched on (TC-3.2-01 to 14). Every test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"app.enquiries.enabled=true", "app.enquiries.privacy-policy-version=2026-12-test"})
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class EnquiryControllerTest {

    static final String URL = "/api/v1/enquiries";
    static final String REFERENCE = "^EXP-\\d{4}-[A-HJ-NP-Z2-9]{6}$";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EnquiryRepository repository;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    /** A project row: published when it has a live snapshot (5.2). */
    private void project(String slug, boolean published, boolean placeholder) {
        jdbc.update("INSERT INTO projects (title, slug, category, short_description, placeholder, live_snapshot) "
                + "VALUES (?, ?, 'corporate-events', 'Test project', ?, " + (published ? "'{}'::jsonb" : "NULL") + ")",
                "Project " + slug, slug, placeholder);
    }

    static Map<String, Object> body() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("enquiryType", "event");
        body.put("fullName", "  Asha Rao ");
        body.put("email", "asha.rao@example.com");
        body.put("phone", "+91 98200 11111");
        body.put("organisation", "Sample Co.");
        body.put("service", "corporate-events");
        body.put("eventDate", "2030-03-14");
        body.put("eventLocation", "Mumbai");
        body.put("audienceSize", "200–300");
        body.put("budget", "₹10–15 lakh");
        body.put("message", "We would like to plan a product launch for our partners.");
        body.put("idempotencyKey", UUID.randomUUID().toString());
        body.put("consent", true);
        body.put("website", ""); // honeypot left empty, as by a person (3.3)
        body.put("fillTimeMs", 8_000); // form open for 8 seconds (3.3)
        return body;
    }

    private ResultActions send(Object body) throws Exception {
        String address = "10.8." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250);
        return mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
                .with(r -> {
                    r.setRemoteAddr(address); // own address per request, so the 3.3 rate limit does not interfere
                    return r;
                }));
    }

    private Enquiry stored(String reference) {
        return repository.findAll().stream().filter(e -> e.getReference().equals(reference)).findFirst().orElseThrow();
    }

    private String referenceOf(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString())
                .at("/respBody/0/reference").asText();
    }

    @Test // TC-3.2-01, TC-3.2-14
    void validEventEnquiryIsStored() throws Exception {
        ResultActions result = send(body())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("201"))
                .andExpect(jsonPath("$.respBody[0].reference").value(matchesPattern(REFERENCE)))
                .andExpect(jsonPath("$.respBody[0].duplicate").value(false))
                .andExpect(jsonPath("$.message").value("Enquiry received"));

        Enquiry enquiry = stored(referenceOf(result));
        assertThat(enquiry.getEnquiryType()).isEqualTo(EnquiryType.EVENT);
        assertThat(enquiry.getStatus()).isEqualTo(EnquiryStatus.NEW);
        assertThat(enquiry.getFullName()).isEqualTo("Asha Rao");
        assertThat(enquiry.getServiceSlug()).isEqualTo("corporate-events");
        assertThat(enquiry.getEventDate()).isEqualTo(LocalDate.of(2030, 3, 14));
        assertThat(enquiry.getBudget()).isEqualTo("₹10–15 lakh");
        assertThat(enquiry.getConsentAt()).isCloseTo(Instant.now(), org.assertj.core.api.Assertions.within(1, ChronoUnit.MINUTES));
        assertThat(enquiry.getPrivacyPolicyVersion()).isEqualTo("2026-12-test");
        assertThat(enquiry.getNotifiedAt()).isNull();
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test // TC-3.2-02
    void fieldsOfOtherTypesAreNotStored() throws Exception {
        Map<String, Object> body = body();
        body.put("enquiryType", "general");
        body.put("partnershipType", "Sponsorship");
        Enquiry enquiry = stored(referenceOf(send(body).andExpect(status().isCreated())));
        assertThat(enquiry.getEnquiryType()).isEqualTo(EnquiryType.GENERAL);
        assertThat(enquiry.getServiceSlug()).isNull();
        assertThat(enquiry.getEventLocation()).isNull();
        assertThat(enquiry.getBudget()).isNull();
        assertThat(enquiry.getPartnershipType()).isNull();
        assertThat(enquiry.getPhone()).isEqualTo("+91 98200 11111");
    }

    @Test // TC-3.2-03
    void missingRequiredFieldsGiveOneErrorEach() throws Exception {
        Map<String, Object> body = body();
        body.remove("fullName");
        body.remove("email");
        body.remove("message");
        send(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation error"))
                .andExpect(jsonPath("$.errors[*].code").value(containsInAnyOrder("VAL_001", "VAL_001", "VAL_001")))
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("fullName", "email", "message")))
                .andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist());
        assertThat(repository.count()).isZero();
    }

    @Test // TC-3.2-04: same message as the form
    void invalidEmailUsesTheFormMessage() throws Exception {
        Map<String, Object> body = body();
        body.put("email", "asha.example.com");
        send(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("email"))
                .andExpect(jsonPath("$.errors[0].message").value("Enter a valid email address, like name@company.com"));
    }

    @Test // TC-3.2-05
    void unknownServiceIsNotStored() throws Exception {
        Map<String, Object> body = body();
        body.put("service", "space-tourism");
        assertThat(stored(referenceOf(send(body).andExpect(status().isCreated()))).getServiceSlug()).isNull();
    }

    @Test // TC-5.6-05: the case study the visitor came from is stored for staff
    void publishedProjectContextIsStored() throws Exception {
        project("ctx-summit", true, false);
        Map<String, Object> body = body();
        body.put("contextProject", "ctx-summit");
        assertThat(stored(referenceOf(send(body).andExpect(status().isCreated()))).getContextProject())
                .isEqualTo("ctx-summit");
    }

    @Test // TC-5.6-05: unknown, unpublished, placeholder or malformed project slugs are ignored, not an error
    void otherProjectContextIsIgnored() throws Exception {
        project("ctx-draft", false, false);
        project("ctx-sample", true, true);
        for (String slug : List.of("ctx-draft", "ctx-sample", "ctx-unknown", "Bad Slug!")) {
            Map<String, Object> body = body();
            body.put("contextProject", slug);
            assertThat(stored(referenceOf(send(body).andExpect(status().isCreated()))).getContextProject())
                    .as(slug).isNull();
        }
    }

    @Test // TC-3.2-06
    void sameIdempotencyKeyStoresOnce() throws Exception {
        Map<String, Object> body = body();
        String first = referenceOf(send(body).andExpect(status().isCreated()));
        send(body)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].reference").value(first))
                .andExpect(jsonPath("$.respBody[0].duplicate").value(true))
                .andExpect(jsonPath("$.message").value("Enquiry already received"));
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test // TC-3.2-07
    void malformedJsonIsRejected() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"fullName\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("REQ_001"));
    }

    @Test // TC-3.2-07: unknown fields are rejected
    void unknownFieldIsRejected() throws Exception {
        Map<String, Object> body = body();
        body.put("isAdmin", true);
        send(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].code").value("REQ_001"));
        assertThat(repository.count()).isZero();
    }

    @Test // TC-3.2-14 (R-3): the client cannot choose the policy version
    void clientSentPolicyVersionIsRejected() throws Exception {
        Map<String, Object> body = body();
        body.put("privacyPolicyVersion", "1999-01");
        send(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].code").value("REQ_001"));
    }

    @Test // TC-3.2-07: more than 16 KB
    void oversizeBodyIsRejected() throws Exception {
        Map<String, Object> body = body();
        body.put("message", "m".repeat(17_000));
        send(body)
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.errors[0].code").value("REQ_413"));
        assertThat(repository.count()).isZero();
    }

    @Test // TC-3.2-07
    void wrongContentTypeIsRejected() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.errors[0].code").value("REQ_004"));
    }

    @Test // TC-3.2-13
    void consentIsRequired() throws Exception {
        Map<String, Object> body = body();
        body.put("consent", false);
        send(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("consent"));
        assertThat(repository.count()).isZero();
    }

    @Test // TC-3.2-09, R-9: logs carry the reference, never personal data
    void personalDataIsNeverLogged(CapturedOutput output) throws Exception {
        int start = output.getAll().length(); // only this test's output
        String reference = referenceOf(send(body()).andExpect(status().isCreated()));
        Map<String, Object> bad = body();
        bad.put("email", "asha.rao.example.com");
        send(bad).andExpect(status().isBadRequest());

        assertThat(output.getAll().substring(start))
                .contains("Enquiry " + reference + " stored")
                .doesNotContain("Asha", "asha.rao", "98200", "product launch", "Sample Co.", "Mumbai");
    }

    @Test // TC-3.2-11
    void browserCallsAreAllowedOnlyFromTheWebsite() throws Exception {
        mockMvc.perform(options(URL).header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
        mockMvc.perform(options(URL).header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @Test // TC-3.2-12
    void endpointIsDocumented() throws Exception {
        String docs = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var post = json.readTree(docs).at("/paths/~1api~1v1~1enquiries/post");
        assertThat(post.isMissingNode()).isFalse();
        List<String> codes = new java.util.ArrayList<>();
        post.get("responses").fieldNames().forEachRemaining(codes::add);
        assertThat(codes).contains("201", "200", "400", "413", "415", "503");
        assertThat(docs).contains("EnquiryRequest", "idempotencyKey", "consent");
    }
}
