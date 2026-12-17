package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static com.nasrotech.exposphere.support.AdminTestSupport.signedIn;
import static com.nasrotech.exposphere.support.AdminTestSupport.withCsrf;
import static com.nasrotech.exposphere.support.EnquiryTestData.receivedAt;
import static com.nasrotech.exposphere.support.EnquiryTestData.save;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.enums.EnquiryType;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.repositories.AuditLogRepository;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Sub-module 4.2: admin enquiry APIs (TC-4.2-01 to 08, 11, 13). Every test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminEnquiryControllerTest {

    static final String URL = "/api/v1/admin/enquiries";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private AdminUserRepository users;
    @Autowired private EnquiryRepository enquiries;
    @Autowired private AuditLogRepository audit;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JdbcTemplate jdbc;

    private AdminUser staff;
    private MockHttpSession session;
    private Enquiry asha;
    private Enquiry ravi;
    private Enquiry meera;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("DELETE FROM enquiries"); // rolled back after each test
        staff = createUser(users, encoder, AdminRole.STAFF);
        session = signedIn(mockMvc, json, staff);
        asha = save(enquiries, "Asha Rao", "asha.rao@example.com", "Sample Co.", EnquiryType.EVENT, "corporate-events");
        ravi = save(enquiries, "Ravi Iyer", "RAVI@example.com", "Test Expo Ltd", EnquiryType.PROPOSAL, null);
        meera = save(enquiries, "Meera Shah", "meera@example.com", null, EnquiryType.GENERAL, null);
        Instant now = Instant.now();
        receivedAt(jdbc, asha, now.minus(Duration.ofDays(3)));
        receivedAt(jdbc, ravi, now.minus(Duration.ofDays(2)));
        receivedAt(jdbc, meera, now.minus(Duration.ofDays(1)));
    }

    private MockHttpServletRequestBuilder change(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return withCsrf(mockMvc, json, session, request).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body));
    }

    private long version(Enquiry enquiry) {
        return jdbc.queryForObject("SELECT version FROM enquiries WHERE id = ?", Long.class, enquiry.getId());
    }

    // TC-4.2-01
    @Test
    void listShowsNewestFirstWithTriageFieldsOnly() throws Exception {
        mockMvc.perform(get(URL).session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Elements", "3"))
                .andExpect(header().string("X-Size", "25"))
                .andExpect(jsonPath("$.respBody[*].reference", contains(meera.getReference(), ravi.getReference(),
                        asha.getReference())))
                .andExpect(jsonPath("$.respBody[0].fullName").value("Meera Shah"))
                .andExpect(jsonPath("$.respBody[0].status").value("NEW"))
                .andExpect(jsonPath("$.respBody[0].receivedAt").isString())
                .andExpect(jsonPath("$.respBody[0].message").doesNotExist())
                .andExpect(jsonPath("$.respBody[0].email").doesNotExist())
                .andExpect(jsonPath("$.respBody[0].phone").doesNotExist());
    }

    // TC-4.2-02
    @Test
    void searchAndFiltersNarrowTheList() throws Exception {
        mockMvc.perform(get(URL).session(session).param("q", "ravi"))
                .andExpect(jsonPath("$.respBody[*].reference", contains(ravi.getReference())));
        mockMvc.perform(get(URL).session(session).param("q", "SAMPLE co"))
                .andExpect(jsonPath("$.respBody[*].reference", contains(asha.getReference())));
        mockMvc.perform(get(URL).session(session).param("q", asha.getReference().toLowerCase()))
                .andExpect(jsonPath("$.respBody[*].reference", contains(asha.getReference())));
        mockMvc.perform(get(URL).session(session).param("q", "ravi@EXAMPLE"))
                .andExpect(jsonPath("$.respBody[*].reference", contains(ravi.getReference())));
        mockMvc.perform(get(URL).session(session).param("type", "GENERAL"))
                .andExpect(jsonPath("$.respBody[*].reference", contains(meera.getReference())));
        mockMvc.perform(get(URL).session(session).param("service", "corporate-events"))
                .andExpect(jsonPath("$.respBody[*].reference", contains(asha.getReference())));
        mockMvc.perform(get(URL).session(session).param("sort", "oldest"))
                .andExpect(jsonPath("$.respBody[0].reference").value(asha.getReference()));
        String yesterday = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).minusDays(1).toString();
        mockMvc.perform(get(URL).session(session).param("from", yesterday))
                .andExpect(jsonPath("$.respBody[*].reference", contains(meera.getReference())));
        mockMvc.perform(get(URL).session(session).param("status", "NEW").param("type", "EVENT").param("q", "asha"))
                .andExpect(jsonPath("$.respBody[*].reference", contains(asha.getReference())));
        // "%" is searched for literally, not as a wildcard
        mockMvc.perform(get(URL).session(session).param("q", "%"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Elements", "0"))
                .andExpect(jsonPath("$.respBody").isEmpty());
    }

    // TC-4.4 "new since last visit": received after an exact time (ISO instant)
    @Test
    void sinceCountsEnquiriesReceivedAfterAMoment() throws Exception {
        String moment = Instant.now().minus(Duration.ofHours(36)).toString();
        mockMvc.perform(get(URL).session(session).param("since", moment).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Elements", "1"));
        mockMvc.perform(get(URL).session(session).param("since", "yesterday"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("since"));
    }

    // TC-4.2-02 (assignee filter), TC-4.2-05
    @Test
    void assignmentIsRecordedAndFilterable() throws Exception {
        AdminUser colleague = createUser(users, encoder, AdminRole.STAFF);
        mockMvc.perform(change(put(URL + "/" + asha.getReference() + "/assignee"),
                        Map.of("userId", colleague.getId(), "version", version(asha))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].assignee.id").value(colleague.getId()))
                .andExpect(jsonPath("$.respBody[0].history[0].kind").value("ASSIGNMENT"));
        mockMvc.perform(get(URL).session(session).param("assignee", String.valueOf(colleague.getId())))
                .andExpect(jsonPath("$.respBody[*].reference", contains(asha.getReference())));
        mockMvc.perform(get(URL).session(session).param("assignee", "none"))
                .andExpect(jsonPath("$.respBody[*].reference",
                        containsInAnyOrder(ravi.getReference(), meera.getReference())));

        Map<String, Object> unassign = new HashMap<>();
        unassign.put("userId", null);
        unassign.put("version", version(asha));
        mockMvc.perform(change(put(URL + "/" + asha.getReference() + "/assignee"), unassign))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].assignee").doesNotExist());

        AdminUser disabled = createUser(users, encoder, AdminRole.STAFF);
        disabled.setEnabled(false);
        users.saveAndFlush(disabled);
        mockMvc.perform(change(put(URL + "/" + asha.getReference() + "/assignee"),
                        Map.of("userId", disabled.getId(), "version", version(asha))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("Choose an active user."));
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.ENQUIRY_ASSIGNED
                && asha.getReference().equals(e.getTargetRef()));
    }

    // TC-4.2-03
    @Test
    void detailShowsEverythingWithHistoryNotesAndEmailStatus() throws Exception {
        mockMvc.perform(get(URL + "/" + asha.getReference()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].reference").value(asha.getReference()))
                .andExpect(jsonPath("$.respBody[0].email").value("asha.rao@example.com"))
                .andExpect(jsonPath("$.respBody[0].phone").value("+91 98200 00000"))
                .andExpect(jsonPath("$.respBody[0].message").value("Test message for Asha Rao"))
                .andExpect(jsonPath("$.respBody[0].privacyPolicyVersion").value("draft-2026-12"))
                .andExpect(jsonPath("$.respBody[0].consentAt").isString())
                .andExpect(jsonPath("$.respBody[0].notifiedAt").doesNotExist())
                .andExpect(jsonPath("$.respBody[0].version").isNumber())
                .andExpect(jsonPath("$.respBody[0].allowedNextStatuses", contains("IN_PROGRESS", "SPAM")))
                .andExpect(jsonPath("$.respBody[0].history").isArray())
                .andExpect(jsonPath("$.respBody[0].notes").isArray());
        mockMvc.perform(get(URL + "/EXP-2612-ZZZZZZ").session(session))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errors[0].code").value("RES_404"));
        mockMvc.perform(get(URL + "/not-a-reference").session(session)).andExpect(status().isNotFound());
    }

    // TC-5.6-05: staff see which case study the enquiry came from (title while the project exists)
    @Test
    void detailShowsTheProjectTheEnquiryCameFrom() throws Exception {
        jdbc.update("INSERT INTO projects (title, slug, category, short_description, live_snapshot) "
                + "VALUES ('Sample Summit', 'ctx-summit', 'corporate-events', 'Test project', '{}'::jsonb)");
        asha.setContextProject("ctx-summit"); // through JPA: this test's session holds the enquiry
        asha = enquiries.saveAndFlush(asha);
        mockMvc.perform(get(URL + "/" + asha.getReference()).session(session))
                .andExpect(jsonPath("$.respBody[0].contextProject.slug").value("ctx-summit"))
                .andExpect(jsonPath("$.respBody[0].contextProject.title").value("Sample Summit"));
        jdbc.update("DELETE FROM projects WHERE slug = 'ctx-summit'");
        mockMvc.perform(get(URL + "/" + asha.getReference()).session(session))
                .andExpect(jsonPath("$.respBody[0].contextProject.slug").value("ctx-summit"))
                .andExpect(jsonPath("$.respBody[0].contextProject.title").doesNotExist());
        asha.setContextProject(null);
        asha = enquiries.saveAndFlush(asha);
        mockMvc.perform(get(URL + "/" + asha.getReference()).session(session))
                .andExpect(jsonPath("$.respBody[0].contextProject").doesNotExist());
    }

    // TC-4.2-04
    @Test
    void statusMovesFollowTheWorkflowAndAreRecorded() throws Exception {
        String ref = asha.getReference();
        mockMvc.perform(change(patch(URL + "/" + ref + "/status"), Map.of("status", "IN_PROGRESS",
                        "version", version(asha))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.respBody[0].history[0].kind").value("STATUS"))
                .andExpect(jsonPath("$.respBody[0].history[0].from").value("NEW"))
                .andExpect(jsonPath("$.respBody[0].history[0].to").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.respBody[0].history[0].actor").value("Test staff"));
        mockMvc.perform(change(patch(URL + "/" + ref + "/status"), Map.of("status", "CLOSED",
                        "version", version(asha))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("BUS_400"))
                .andExpect(jsonPath("$.errors[0].message").value(
                        "An enquiry cannot move from In progress to Closed. Allowed: Contacted, Spam."));
        mockMvc.perform(change(patch(URL + "/" + ref + "/status"), Map.of("status", "CONTACTED",
                "version", version(asha)))).andExpect(status().isOk());
        mockMvc.perform(change(patch(URL + "/" + ref + "/status"), Map.of("status", "CLOSED",
                        "version", version(asha), "reason", "Event planned with another agency")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].closedReason").value("Event planned with another agency"))
                .andExpect(jsonPath("$.respBody[0].allowedNextStatuses", contains("IN_PROGRESS", "SPAM")));
        mockMvc.perform(change(patch(URL + "/" + ref + "/status"), Map.of("status", "IN_PROGRESS",
                        "version", version(asha))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].closedReason").doesNotExist());
        mockMvc.perform(change(patch(URL + "/" + ravi.getReference() + "/status"), Map.of("status", "SPAM",
                "version", version(ravi)))).andExpect(status().isOk());

        assertThat(audit.findAll()).filteredOn(e -> e.getAction() == AuditAction.ENQUIRY_STATUS_CHANGED
                && ref.equals(e.getTargetRef())).hasSize(4)
                .allSatisfy(e -> assertThat(e.getDetail()).doesNotContain("Asha", "agency"));
        assertThat(jdbc.queryForObject("SELECT modified_by FROM enquiries WHERE id = ?", String.class, asha.getId()))
                .isEqualTo(staff.getEmail());
    }

    // TC-4.2-04 (concurrent change)
    @Test
    void aChangeBasedOnAnOldVersionIsRefused() throws Exception {
        long old = version(asha);
        mockMvc.perform(change(patch(URL + "/" + asha.getReference() + "/status"),
                Map.of("status", "IN_PROGRESS", "version", old))).andExpect(status().isOk());
        mockMvc.perform(change(patch(URL + "/" + asha.getReference() + "/status"),
                        Map.of("status", "SPAM", "version", old)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].code").value("RES_412"))
                .andExpect(jsonPath("$.errors[0].message").value(
                        "Someone else changed this enquiry. Reload it and try again."));
    }

    // TC-4.2-06
    @Test
    void notesAreSavedWithAuthorNewestFirstAndLimited() throws Exception {
        String ref = asha.getReference();
        mockMvc.perform(change(post(URL + "/" + ref + "/notes"), Map.of("body", "Called, left a message.")))
                .andExpect(status().isCreated());
        mockMvc.perform(change(post(URL + "/" + ref + "/notes"), Map.of("body", "<script>alert(1)</script>")))
                .andExpect(status().isCreated());
        mockMvc.perform(get(URL + "/" + ref).session(session))
                .andExpect(jsonPath("$.respBody[0].notes[0].body").value("<script>alert(1)</script>"))
                .andExpect(jsonPath("$.respBody[0].notes[0].author").value("Test staff"))
                .andExpect(jsonPath("$.respBody[0].notes[1].body").value("Called, left a message."));
        mockMvc.perform(change(post(URL + "/" + ref + "/notes"), Map.of("body", "x".repeat(2001))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("body"))
                .andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist());
        mockMvc.perform(change(post(URL + "/" + ref + "/notes"), Map.of("body", "   ")))
                .andExpect(status().isBadRequest());
        assertThat(audit.findAll()).filteredOn(e -> e.getAction() == AuditAction.ENQUIRY_NOTE_ADDED)
                .hasSize(2).allSatisfy(e -> assertThat(e.getDetail()).isNull()); // the note text is never audited
    }

    // TC-4.2-07
    @Test
    void acknowledgementCanBeSentAgainAndIsOnlyLoggedInDevelopment() throws Exception {
        mockMvc.perform(withCsrf(mockMvc, json, session,
                        post(URL + "/" + asha.getReference() + "/resend-acknowledgement")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respBody[0].sent").value(false))
                .andExpect(jsonPath("$.message").value(containsString("development mode")));
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.ENQUIRY_ACKNOWLEDGEMENT_RESENT
                && asha.getReference().equals(e.getTargetRef()));
    }

    // TC-4.2-08
    @Test
    void onlyAnAdminCanDeleteAndMustConfirmTheReference() throws Exception {
        String ref = asha.getReference();
        mockMvc.perform(change(post(URL + "/" + ref + "/notes"), Map.of("body", "Note before deletion")))
                .andExpect(status().isCreated());
        mockMvc.perform(withCsrf(mockMvc, json, session, delete(URL + "/" + ref)).param("confirm", ref))
                .andExpect(status().isForbidden());

        MockHttpSession admin = signedIn(mockMvc, json, createUser(users, encoder, AdminRole.ADMIN));
        mockMvc.perform(withCsrf(mockMvc, json, admin, delete(URL + "/" + ref)).param("confirm", "EXP-WRONG"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("Type the enquiry reference to confirm deletion."));
        mockMvc.perform(withCsrf(mockMvc, json, admin, delete(URL + "/" + ref)).param("confirm", ref))
                .andExpect(status().isOk());

        assertThat(enquiries.findById(asha.getId())).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM enquiry_notes WHERE enquiry_id = ?", Integer.class,
                asha.getId())).isZero();
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.ENQUIRY_DELETED
                && ref.equals(e.getTargetRef()) && e.getDetail() == null);
    }

    // TC-4.2-13
    @Test
    void badFiltersAreRefusedWithSafeMessages() throws Exception {
        mockMvc.perform(get(URL).session(session).param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("size"));
        mockMvc.perform(get(URL).session(session).param("status", "WON"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("status"));
        mockMvc.perform(get(URL).session(session).param("from", "yesterday"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(URL).session(session).param("sort", "random"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(change(patch(URL + "/" + asha.getReference() + "/status"),
                        Map.of("status", "WON", "version", 0)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(change(patch(URL + "/" + asha.getReference() + "/status"),
                        Map.of("status", "CLOSED", "version", 0, "reason", "x".repeat(301))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void assigneesListsActiveUsersForEveryone() throws Exception {
        AdminUser off = createUser(users, encoder, AdminRole.STAFF);
        off.setEnabled(false);
        users.saveAndFlush(off);
        String body = mockMvc.perform(get("/api/v1/admin/assignees").session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).contains("\"id\":" + staff.getId()).doesNotContain("\"id\":" + off.getId() + ",")
                .doesNotContain("passwordHash", "@example.com");
    }
}
