package com.nasrotech.exposphere.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;

import com.nasrotech.exposphere.models.EmailMessage;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Sub-module 3.4: development mode only logs (TC-3.4-07). */
@ExtendWith(OutputCaptureExtension.class)
class LoggingEnquiryMailerTest {

    @Test // TC-3.4-07
    void logsTheReferenceOnlyAndDeliversNothing(CapturedOutput output) {
        EmailMessage mail = new EmailMessage("acknowledgement", "EXP-2612-7K3M9Q", List.of("asha.rao@example.com"),
                null, "We have received your enquiry (EXP-2612-7K3M9Q)", "Thank you, Asha", "<p>Thank you, Asha</p>");
        assertThat(new LoggingEnquiryMailer().send(mail)).isFalse();
        assertThat(output.getAll())
                .contains("Acknowledgement email for EXP-2612-7K3M9Q not sent (development mode, MAIL_ENABLED=false)")
                .doesNotContain("asha.rao", "Asha");
    }
}
