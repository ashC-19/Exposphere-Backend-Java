package com.nasrotech.exposphere.support;

import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.enums.EnquiryType;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.jdbc.core.JdbcTemplate;

/** Fake enquiries for admin tests (Phase 4). Names and addresses are invented; emails use example.com. */
public final class EnquiryTestData {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private EnquiryTestData() {}

    public static String reference() {
        StringBuilder code = new StringBuilder("EXP-2612-");
        for (int i = 0; i < 6; i++) {
            code.append(ALPHABET.charAt(ThreadLocalRandom.current().nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    public static Enquiry enquiry(String fullName, String email, String organisation, EnquiryType type,
            String service) {
        Enquiry e = new Enquiry();
        e.setReference(reference());
        e.setIdempotencyKey(UUID.randomUUID());
        e.setEnquiryType(type);
        e.setFullName(fullName);
        e.setEmail(email);
        e.setPhone("+91 98200 00000");
        e.setOrganisation(organisation);
        e.setServiceSlug(service);
        e.setMessage("Test message for " + fullName);
        e.setConsentAt(Instant.now());
        e.setPrivacyPolicyVersion("draft-2026-12");
        return e;
    }

    public static Enquiry save(EnquiryRepository repository, String fullName, String email, String organisation,
            EnquiryType type, String service) {
        return repository.saveAndFlush(enquiry(fullName, email, organisation, type, service));
    }

    /** Moves an enquiry's received time, e.g. to test sorting, date filters and retention. */
    public static void receivedAt(JdbcTemplate jdbc, Enquiry enquiry, Instant at) {
        jdbc.update("UPDATE enquiries SET created_on = ? WHERE id = ?", java.sql.Timestamp.from(at), enquiry.getId());
    }
}
