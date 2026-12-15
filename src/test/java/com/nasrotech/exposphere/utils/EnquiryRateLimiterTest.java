package com.nasrotech.exposphere.utils;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** Sub-module 3.3: per-address limits, kept in memory only (TC-3.3-03, 05, 06). */
class EnquiryRateLimiterTest {

    /** A clock the test can move forward. */
    static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final TestClock clock = new TestClock();
    private final EnquiryRateLimiter limiter = new EnquiryRateLimiter(clock, 5, Duration.ofMinutes(10), 20, Duration.ofDays(1));

    @Test // TC-3.3-03
    void sixthEnquiryInTenMinutesIsRefused() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.retryAfter("203.0.113.5")).isEmpty();
            limiter.record("203.0.113.5");
            clock.advance(Duration.ofMinutes(1));
        }
        // First one was 5 minutes ago: it leaves the window in 5 minutes
        assertThat(limiter.retryAfter("203.0.113.5")).contains(Duration.ofMinutes(5));
    }

    @Test // TC-3.3-03: other addresses are not affected
    void otherAddressesAreNotAffected() {
        for (int i = 0; i < 5; i++) {
            limiter.record("203.0.113.5");
        }
        assertThat(limiter.retryAfter("203.0.113.5")).isPresent();
        assertThat(limiter.retryAfter("198.51.100.7")).isEmpty();
    }

    @Test // TC-3.3-03: the window resets
    void windowResetsAfterTenMinutes() {
        for (int i = 0; i < 5; i++) {
            limiter.record("203.0.113.5");
        }
        clock.advance(Duration.ofMinutes(10).plusSeconds(1));
        assertThat(limiter.retryAfter("203.0.113.5")).isEmpty();
    }

    @Test // TC-3.3-03: 20 per day
    void twentyFirstEnquiryInADayIsRefused() {
        for (int i = 0; i < 20; i++) {
            assertThat(limiter.retryAfter("203.0.113.5")).as("enquiry %d", i + 1).isEmpty();
            limiter.record("203.0.113.5");
            clock.advance(Duration.ofMinutes(11));
        }
        Duration wait = limiter.retryAfter("203.0.113.5").orElseThrow();
        // The first of the 20 was 220 minutes ago; it leaves the 24-hour window in 24h - 220min
        assertThat(wait).isEqualTo(Duration.ofDays(1).minusMinutes(220));
    }

    @Test // TC-3.3-05: addresses are not kept, only salted hashes
    void addressesAreNotStored() {
        limiter.record("203.0.113.5");
        assertThat(limiter.trackedKeys()).hasSize(1).noneMatch(k -> k.contains("203.0.113.5"));
    }

    @Test // TC-3.3-06: entries expire, memory does not grow
    void entriesExpire() {
        for (int i = 0; i < 1_000; i++) {
            limiter.record("10.0." + (i / 256) + "." + (i % 256));
        }
        assertThat(limiter.trackedKeys()).hasSize(1_000);
        clock.advance(Duration.ofDays(1).plusSeconds(1));
        limiter.record("192.0.2.1"); // any activity cleans up
        assertThat(limiter.trackedKeys()).hasSize(1);
    }

    @Test // TC-3.3-06: a hard ceiling even under an attack from many addresses
    void numberOfTrackedAddressesIsCapped() {
        EnquiryRateLimiter small = new EnquiryRateLimiter(clock, 5, Duration.ofMinutes(10), 20, Duration.ofDays(1), 100);
        for (int i = 0; i < 500; i++) {
            small.record("10.1." + (i / 256) + "." + (i % 256));
        }
        assertThat(small.trackedKeys()).hasSizeLessThanOrEqualTo(100);
    }
}
