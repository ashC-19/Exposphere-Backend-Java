package com.nasrotech.exposphere.repositories;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.enums.EnquiryStatus;
import com.nasrotech.exposphere.enums.EnquiryType;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sub-module 3.1: the enquiries table on PostgreSQL (TC-3.1-02, 03, 04, 09). Every test runs in a transaction that
 * is rolled back, so nothing is left in exposphere_test (TC-3.1-07).
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class EnquiryRepositoryTest {

    @Autowired
    private EnquiryRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    static Enquiry minimal(String reference) {
        Enquiry enquiry = new Enquiry();
        enquiry.setReference(reference);
        enquiry.setIdempotencyKey(UUID.randomUUID());
        enquiry.setEnquiryType(EnquiryType.GENERAL);
        enquiry.setFullName("Asha Rao");
        enquiry.setEmail("asha@example.com");
        enquiry.setMessage("We would like to plan a launch event.");
        enquiry.setConsentAt(Instant.parse("2026-12-15T10:00:00Z"));
        enquiry.setPrivacyPolicyVersion("2026-12");
        return enquiry;
    }

    private Enquiry reload(Enquiry saved) {
        entityManager.flush();
        entityManager.clear();
        return repository.findById(saved.getId()).orElseThrow();
    }

    @Test // TC-3.1-03
    void everyFieldRoundTrips() {
        Enquiry enquiry = minimal("EXP-2612-7K3M9Q");
        enquiry.setEnquiryType(EnquiryType.EVENT);
        enquiry.setPhone("+91 98200 00000");
        enquiry.setOrganisation("Sample Co.");
        enquiry.setServiceSlug("corporate-events");
        enquiry.setEventDate(LocalDate.of(2027, 3, 14));
        enquiry.setEventLocation("Mumbai");
        enquiry.setAudienceSize("200–300");
        enquiry.setBudget("₹10–15 lakh");
        enquiry.setProposalDeadline(LocalDate.of(2027, 1, 31));
        enquiry.setProjectReference("PRJ-7");
        enquiry.setPartnershipType("Sponsor");
        enquiry.setNotifiedAt(Instant.parse("2026-12-15T10:00:05Z"));
        enquiry.setAcknowledgedAt(Instant.parse("2026-12-15T10:00:06Z"));

        Enquiry found = reload(repository.save(enquiry));

        assertThat(found).usingRecursiveComparison()
                .ignoringFields("id", "createdOn", "modifiedOn")
                .isEqualTo(enquiry);
        assertThat(found.getStatus()).isEqualTo(EnquiryStatus.NEW);
        assertThat(found.getCreatedOn()).isCloseTo(Instant.now(), org.assertj.core.api.Assertions.within(1, ChronoUnit.MINUTES));
    }

    @Test // TC-5.6-05 (Flyway V7): the project context is an optional slug, checked by the database too
    void contextProjectIsAnOptionalSlug() {
        Enquiry enquiry = minimal("EXP-2612-CTXCTX");
        enquiry.setContextProject("sample-summit-2026");
        assertThat(reload(repository.saveAndFlush(enquiry)).getContextProject()).isEqualTo("sample-summit-2026");
        assertThat(reload(repository.saveAndFlush(minimal("EXP-2612-CTXNUN"))).getContextProject()).isNull();
        Enquiry bad = minimal("EXP-2612-CTXBAD");
        bad.setContextProject("Not A Slug");
        assertThatThrownBy(() -> repository.saveAndFlush(bad)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test // TC-3.1-03: optional fields stay null
    void optionalFieldsMayBeEmpty() {
        Enquiry found = reload(repository.save(minimal("EXP-2612-ABCDEF")));
        assertThat(found.getPhone()).isNull();
        assertThat(found.getEventDate()).isNull();
        assertThat(found.getNotifiedAt()).isNull();
        assertThat(found.getStatus()).isEqualTo(EnquiryStatus.NEW);
    }

    @Test // TC-3.1-09: the same instant whatever the JVM timezone
    void timestampsAreStoredAsInstants() {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
            Enquiry saved = repository.save(minimal("EXP-2612-TZTZTZ"));
            entityManager.flush();
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
            entityManager.clear();
            assertThat(repository.findById(saved.getId()).orElseThrow().getConsentAt())
                    .isEqualTo(Instant.parse("2026-12-15T10:00:00Z"));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test // TC-3.1-09
    void timestampColumnsCarryTheTimezone() {
        List<String> types = jdbc.queryForList("""
                SELECT data_type FROM information_schema.columns
                WHERE table_name = 'enquiries'
                  AND column_name IN ('consent_at', 'notified_at', 'acknowledged_at', 'created_on', 'modified_on')""",
                String.class);
        assertThat(types).hasSize(5).containsOnly("timestamp with time zone");
    }

    @Test // TC-3.1-04
    void searchAndUniqueIndexesExist() {
        List<String> definitions = jdbc.queryForList(
                "SELECT indexdef FROM pg_indexes WHERE tablename = 'enquiries'", String.class);
        assertThat(definitions)
                .anyMatch(d -> d.contains("(created_on)"))
                .anyMatch(d -> d.contains("(status)"))
                .anyMatch(d -> d.contains("lower((email)::text)"))
                .anyMatch(d -> d.startsWith("CREATE UNIQUE INDEX") && d.contains("(reference)"))
                .anyMatch(d -> d.startsWith("CREATE UNIQUE INDEX") && d.contains("(idempotency_key)"));
    }

    @Test // TC-3.1-02
    void duplicateReferenceIsRejected() {
        repository.saveAndFlush(minimal("EXP-2612-DUPDUP"));
        assertThatThrownBy(() -> repository.saveAndFlush(minimal("EXP-2612-DUPDUP")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test // TC-3.1-02
    void duplicateIdempotencyKeyIsRejected() {
        Enquiry first = repository.saveAndFlush(minimal("EXP-2612-AAAAAA"));
        Enquiry second = minimal("EXP-2612-BBBBBB");
        second.setIdempotencyKey(first.getIdempotencyKey());
        assertThatThrownBy(() -> repository.saveAndFlush(second)).isInstanceOf(DataIntegrityViolationException.class);
    }

    /** Inserts one row with plain SQL so the database's own rules are tested, not Java's. */
    private void insert(String column, Object value) {
        String sql = """
                INSERT INTO enquiries (reference, idempotency_key, enquiry_type, full_name, email, message,
                                       consent_at, privacy_policy_version, created_on, %s)
                VALUES ('EXP-2612-SQLSQL', gen_random_uuid(), 'GENERAL', 'Asha Rao', 'asha@example.com',
                        'A message long enough.', now(), '2026-12', now(), ?)""";
        jdbc.update(sql.formatted(column), value);
    }

    private void insertRaw(String reference, String type, String status, String name, String email, String message,
                           boolean withConsent) {
        jdbc.update("""
                INSERT INTO enquiries (reference, idempotency_key, enquiry_type, status, full_name, email, message,
                                       consent_at, privacy_policy_version, created_on)
                VALUES (?, gen_random_uuid(), ?, ?, ?, ?, ?, %s, '2026-12', now())"""
                .formatted(withConsent ? "now()" : "NULL"), reference, type, status, name, email, message);
    }

    @Test // TC-3.1-02: a valid raw row is accepted, so the failures below are caused by the single bad value
    void aValidRowIsAccepted() {
        insertRaw("EXP-2612-GVVDGD", "EVENT", "NEW", "Asha Rao", "asha@example.com", "Hello there!", true);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM enquiries", Integer.class)).isEqualTo(1);
    }

    @Test // TC-3.1-02
    void unknownTypeIsRejected() {
        assertThatThrownBy(() -> insertRaw("EXP-2612-TYPEXX", "WEDDING", "NEW", "Asha", "a@b.co", "Hello there", true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test // TC-3.1-02; statuses widened in 4.2 (V4), a value outside them is still refused
    void unknownStatusIsRejected() {
        assertThatThrownBy(() -> insertRaw("EXP-2612-STATXX", "EVENT", "WON", "Asha", "a@b.co", "Hello there", true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test // TC-3.1-02
    void blankNameIsRejected() {
        assertThatThrownBy(() -> insertRaw("EXP-2612-NAMEXX", "EVENT", "NEW", "   ", "a@b.co", "Hello there", true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test // TC-3.1-02
    void blankEmailIsRejected() {
        assertThatThrownBy(() -> insertRaw("EXP-2612-MAILXX", "EVENT", "NEW", "Asha", " ", "Hello there", true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test // TC-3.1-02
    void blankMessageIsRejected() {
        assertThatThrownBy(() -> insertRaw("EXP-2612-MSGXXX", "EVENT", "NEW", "Asha", "a@b.co", "", true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test // TC-3.1-02: nothing is stored without consent
    void missingConsentIsRejected() {
        assertThatThrownBy(() -> insertRaw("EXP-2612-CONSXX", "EVENT", "NEW", "Asha", "a@b.co", "Hello there", false))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // One rejected statement per test: PostgreSQL refuses further statements in an aborted transaction.
    @Test // TC-3.1-02
    void referenceWithLookAlikeCharactersIsRejected() {
        assertThatThrownBy(() -> insertRaw("EXP-2612-OI0I01", "EVENT", "NEW", "Asha", "a@b.co", "Hello there", true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test // TC-3.1-02
    void referenceInAnotherFormatIsRejected() {
        assertThatThrownBy(() -> insertRaw("ENQ-1", "EVENT", "NEW", "Asha", "a@b.co", "Hello there", true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test // TC-3.1-02
    void overLengthMessageIsRejected() {
        assertThatThrownBy(() -> insertRaw("EXP-2612-LONGXX", "EVENT", "NEW", "Asha", "a@b.co", "x".repeat(2001), true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test // TC-3.1-02
    void overLengthOptionalFieldIsRejected() {
        assertThatThrownBy(() -> insert("budget", "x".repeat(151))).isInstanceOf(DataIntegrityViolationException.class);
    }
}
