package com.nasrotech.exposphere.serviceImpl;

import static com.nasrotech.exposphere.support.EnquiryTestData.receivedAt;
import static com.nasrotech.exposphere.support.EnquiryTestData.save;
import static org.assertj.core.api.Assertions.assertThat;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.enums.EnquiryType;
import com.nasrotech.exposphere.repositories.AuditLogRepository;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.service.EnquiryRetentionService;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** TC-4.2-09: the daily purge job is off until a retention period is set (Q-4.2-3). */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class EnquiryRetentionTest {

    @Autowired private EnquiryRetentionService retention;
    @Autowired private EnquiryRepository enquiries;
    @Autowired private AuditLogRepository audit;
    @Autowired private AppProperties props;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void offWhileNoPeriodIsSet() {
        Enquiry old = save(enquiries, "Old Enquiry", "old@example.com", null, EnquiryType.GENERAL, null);
        receivedAt(jdbc, old, Instant.now().minus(Duration.ofDays(4000)));
        props.getEnquiries().setRetentionDays(0);
        assertThat(retention.purgeExpired()).isZero();
        assertThat(enquiries.findById(old.getId())).isPresent();
    }

    @Test
    void deletesOnlyOlderEnquiriesOnceAPeriodIsSet() {
        Enquiry old = save(enquiries, "Old Enquiry", "old@example.com", null, EnquiryType.GENERAL, null);
        Enquiry recent = save(enquiries, "Recent Enquiry", "recent@example.com", null, EnquiryType.GENERAL, null);
        receivedAt(jdbc, old, Instant.now().minus(Duration.ofDays(400)));
        receivedAt(jdbc, recent, Instant.now().minus(Duration.ofDays(10)));
        jdbc.update("INSERT INTO enquiry_notes (enquiry_id, author_label, body, created_on) VALUES (?, 'x', 'n', now())",
                old.getId());
        props.getEnquiries().setRetentionDays(365);
        try {
            assertThat(retention.purgeExpired()).isEqualTo(1);
        } finally {
            props.getEnquiries().setRetentionDays(0);
        }
        assertThat(enquiries.findById(old.getId())).isEmpty();
        assertThat(enquiries.findById(recent.getId())).isPresent();
        assertThat(audit.findAll()).anyMatch(e -> e.getAction() == AuditAction.ENQUIRIES_PURGED
                && "system:retention".equals(e.getActorLabel()) && e.getDetail().contains("1 enquir"));
    }
}
