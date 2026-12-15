package com.nasrotech.exposphere.utils;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Sub-module 3.1: enquiry reference format EXP-YYMM-XXXXXX (TC-3.1-05). */
class EnquiryReferenceGeneratorTest {

    private static final String FORMAT = "^EXP-\\d{4}-[A-HJ-NP-Z2-9]{6}$";

    private static EnquiryReferenceGenerator at(String instant) {
        return new EnquiryReferenceGenerator(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC), new SecureRandom());
    }

    @Test // TC-3.1-05
    void matchesTheAgreedFormat() {
        String reference = at("2026-12-15T10:00:00Z").next();
        assertThat(reference).matches(FORMAT).startsWith("EXP-2612-");
    }

    @Test // TC-3.1-05: year and month come from India time, not UTC
    void usesIndiaTimeForYearAndMonth() {
        // 31 Dec 2026 20:00 UTC is 1 Jan 2027 01:30 in India
        assertThat(at("2026-12-31T20:00:00Z").next()).startsWith("EXP-2701-");
        assertThat(at("2026-12-31T18:00:00Z").next()).startsWith("EXP-2612-");
    }

    @Test // TC-3.1-05: no look-alike characters
    void neverUsesLookAlikeCharacters() {
        EnquiryReferenceGenerator generator = at("2026-12-15T10:00:00Z");
        for (int i = 0; i < 2_000; i++) {
            assertThat(generator.next().substring(9)).doesNotContain("0", "O", "1", "I");
        }
    }

    @Test // TC-3.1-05
    void tenThousandReferencesAreAllDifferent() {
        EnquiryReferenceGenerator generator = at("2026-12-15T10:00:00Z");
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            assertThat(seen.add(generator.next())).as("duplicate reference").isTrue();
        }
    }
}
