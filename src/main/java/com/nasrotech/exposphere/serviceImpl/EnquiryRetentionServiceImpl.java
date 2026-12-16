package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.service.AuditService;
import com.nasrotech.exposphere.service.EnquiryRetentionService;
import java.time.Clock;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EnquiryRetentionServiceImpl implements EnquiryRetentionService {

    private static final Logger log = LoggerFactory.getLogger(EnquiryRetentionServiceImpl.class);

    private final EnquiryRepository enquiries;
    private final AuditService audit;
    private final AppProperties props;
    private final Clock clock;

    /** Every night at 03:30 India time. Does nothing while ENQUIRY_RETENTION_DAYS is 0. */
    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Kolkata")
    public void nightly() {
        purgeExpired();
    }

    @Override
    @Transactional
    public int purgeExpired() {
        int days = props.getEnquiries().getRetentionDays();
        if (days <= 0) {
            return 0;
        }
        int deleted = enquiries.deleteReceivedBefore(clock.instant().minus(Duration.ofDays(days)));
        if (deleted > 0) {
            String detail = "Deleted " + deleted + (deleted == 1 ? " enquiry" : " enquiries") + " older than " + days
                    + " days";
            audit.recordAs(null, "system:retention", AuditAction.ENQUIRIES_PURGED, "ENQUIRY", null, detail);
            log.info("Retention: {}", detail);
        }
        return deleted;
    }
}
