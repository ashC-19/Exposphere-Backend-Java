package com.nasrotech.exposphere.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Says at startup whether the public enquiry form is collecting personal data (R-10). Switched on it is a warning, so it
 * stands out in production logs: it must only be on together with the published, approved Privacy Policy.
 */
@Component
public class EnquiryStartupReport {

    private static final Logger log = LoggerFactory.getLogger(EnquiryStartupReport.class);

    private final AppProperties props;

    public EnquiryStartupReport(AppProperties props) {
        this.props = props;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void report() {
        String emails = props.getMail().isEnabled() ? "emails: sent over SMTP" : "emails: development mode, not sent";
        if (props.getEnquiries().isEnabled()) {
            log.warn("Online enquiries are ON (ENQUIRIES_ENABLED=true): the public form stores personal data under "
                    + "Privacy Policy version {}; {}", props.getEnquiries().getPrivacyPolicyVersion(), emails);
        } else {
            log.info("Online enquiries are off (ENQUIRIES_ENABLED=false): POST /api/v1/enquiries answers 503");
        }
    }
}
