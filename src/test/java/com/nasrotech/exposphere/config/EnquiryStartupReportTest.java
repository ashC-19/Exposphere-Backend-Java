package com.nasrotech.exposphere.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Sub-module 3.6 (R-10): startup says clearly whether the public form stores personal data (TC-3.6-07). */
@ExtendWith(OutputCaptureExtension.class)
class EnquiryStartupReportTest {

    @Test
    void enabledLogsAWarning(CapturedOutput output) {
        AppProperties props = new AppProperties();
        props.getEnquiries().setEnabled(true);
        props.getEnquiries().setPrivacyPolicyVersion("2027-01");
        new EnquiryStartupReport(props).report();
        assertThat(output.getAll())
                .contains("WARN")
                .contains("Online enquiries are ON (ENQUIRIES_ENABLED=true)")
                .contains("Privacy Policy version 2027-01")
                .contains("emails: development mode, not sent");
    }

    @Test
    void disabledSaysSo(CapturedOutput output) {
        new EnquiryStartupReport(new AppProperties()).report();
        assertThat(output.getAll()).contains("Online enquiries are off (ENQUIRIES_ENABLED=false)").doesNotContain("WARN");
    }

    @Test
    void realSendingIsReported(CapturedOutput output) {
        AppProperties props = new AppProperties();
        props.getEnquiries().setEnabled(true);
        props.getMail().setEnabled(true);
        new EnquiryStartupReport(props).report();
        assertThat(output.getAll()).contains("emails: sent over SMTP");
    }
}
