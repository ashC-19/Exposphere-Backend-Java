package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static com.nasrotech.exposphere.support.AdminTestSupport.signedIn;
import static com.nasrotech.exposphere.support.AdminTestSupport.withCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.entities.AuditLogEntry;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.repositories.AuditLogRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * TC-4.6-01 / 03: the whole Phase 4 workflow on one enquiry, from the website's submission to the ADMIN delete, with
 * the history and audit it leaves and the logs it writes. Rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"app.enquiries.enabled=true", "app.enquiries.privacy-policy-version=2026-12-test"})
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class AdminWorkflowEndToEndTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private AdminUserRepository users;
    @Autowired private AuditLogRepository audit;
    @Autowired private PasswordEncoder encoder;

    private MockHttpServletRequestBuilder change(MockHttpSession session, MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        return withCsrf(mockMvc, json, session, request).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body));
    }

    private JsonNode detail(MockHttpSession session, String reference) throws Exception {
        String body = mockMvc.perform(get("/api/v1/admin/enquiries/" + reference).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).path("respBody").get(0);
    }

    @Test
    void websiteEnquiryIsWorkedToClosedThenDeletedWithCompleteHistoryAndAudit(CapturedOutput output) throws Exception {
        // 1. A visitor sends the Contact form (what the website posts).
        Map<String, Object> form = EnquiryControllerTest.body();
        form.put("fullName", "Workflow Visitor");
        form.put("email", "workflow.visitor@example.com");
        form.put("message", "Please call me about a <b>launch</b>. Private detail 7731.");
        String created = mockMvc.perform(post("/api/v1/enquiries").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(form)).with(r -> {
                            r.setRemoteAddr("10.46.1.1");
                            return r;
                        }))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String reference = json.readTree(created).path("respBody").get(0).path("reference").asText();

        // 2. Staff find it in the list.
        AdminUser staff = createUser(users, encoder, AdminRole.STAFF);
        AdminUser admin = createUser(users, encoder, AdminRole.ADMIN);
        MockHttpSession staffSession = signedIn(mockMvc, json, staff);
        mockMvc.perform(get("/api/v1/admin/enquiries").session(staffSession).param("q", reference))
                .andExpect(jsonPath("$.respBody[*].reference", contains(reference)))
                .andExpect(jsonPath("$.respBody[0].status").value("NEW"));

        // 3. Open, assign, note, and move through the statuses to Closed.
        String base = "/api/v1/admin/enquiries/" + reference;
        mockMvc.perform(change(staffSession, put(base + "/assignee"),
                Map.of("userId", staff.getId(), "version", detail(staffSession, reference).path("version").asLong())))
                .andExpect(status().isOk());
        mockMvc.perform(change(staffSession, post(base + "/notes"), Map.of("body", "Called back, sending a proposal.")))
                .andExpect(status().isCreated());
        for (String next : List.of("IN_PROGRESS", "CONTACTED", "CLOSED")) {
            long version = detail(staffSession, reference).path("version").asLong();
            Map<String, Object> body = next.equals("CLOSED")
                    ? Map.of("status", next, "version", version, "reason", "Event booked")
                    : Map.of("status", next, "version", version);
            mockMvc.perform(change(staffSession, patch(base + "/status"), body)).andExpect(status().isOk());
        }

        JsonNode closed = detail(staffSession, reference);
        assertThat(closed.path("status").asText()).isEqualTo("CLOSED");
        assertThat(closed.path("closedReason").asText()).isEqualTo("Event booked");
        assertThat(closed.path("notes")).hasSize(1);
        List<String> history = new java.util.ArrayList<>();
        closed.path("history").forEach(h -> history.add(h.path("kind").asText() + ":" + h.path("to").asText()));
        assertThat(history).containsExactlyInAnyOrder("ASSIGNMENT:" + staff.getDisplayName(), "STATUS:IN_PROGRESS",
                "STATUS:CONTACTED", "STATUS:CLOSED");

        // 4. STAFF cannot delete; ADMIN can, after confirming the reference.
        mockMvc.perform(withCsrf(mockMvc, json, staffSession, delete(base).param("confirm", reference)))
                .andExpect(status().isForbidden());
        MockHttpSession adminSession = signedIn(mockMvc, json, admin);
        mockMvc.perform(withCsrf(mockMvc, json, adminSession, delete(base).param("confirm", reference)))
                .andExpect(status().isOk());
        mockMvc.perform(get(base).session(adminSession)).andExpect(status().isNotFound());

        // Audit: every action, by the right person, about this reference, without the visitor's data.
        List<AuditLogEntry> entries = audit.findAll().stream().filter(e -> reference.equals(e.getTargetRef())).toList();
        assertThat(entries).extracting(AuditLogEntry::getAction).containsExactlyInAnyOrder(
                AuditAction.ENQUIRY_ASSIGNED, AuditAction.ENQUIRY_NOTE_ADDED, AuditAction.ENQUIRY_STATUS_CHANGED,
                AuditAction.ENQUIRY_STATUS_CHANGED, AuditAction.ENQUIRY_STATUS_CHANGED, AuditAction.ENQUIRY_DELETED);
        assertThat(entries).filteredOn(e -> e.getAction() != AuditAction.ENQUIRY_DELETED)
                .allMatch(e -> staff.getId().equals(e.getActorUserId()));
        assertThat(entries).filteredOn(e -> e.getAction() == AuditAction.ENQUIRY_DELETED)
                .allMatch(e -> admin.getId().equals(e.getActorUserId()));
        assertThat(entries).allSatisfy(e -> assertThat(String.valueOf(e.getDetail()))
                .doesNotContain("Workflow Visitor", "workflow.visitor", "7731", "Called back"));

        // Logs (TC-4.6-03): no visitor data or note text. (Session ids: AuthControllerTest, with real ids.)
        assertThat(output.getAll()).doesNotContain("Workflow Visitor", "workflow.visitor@example.com", "7731",
                "Called back");
    }
}
