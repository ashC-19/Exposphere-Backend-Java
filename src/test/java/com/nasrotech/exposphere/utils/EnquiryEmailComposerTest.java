package com.nasrotech.exposphere.utils;

import static org.assertj.core.api.Assertions.assertThat;

import com.nasrotech.exposphere.config.MailConfig;
import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.enums.EnquiryType;
import com.nasrotech.exposphere.models.EmailMessage;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Sub-module 3.4: content of the two emails (TC-3.4-04, 05, 09). */
public class EnquiryEmailComposerTest {

    private final EnquiryEmailComposer composer = new EnquiryEmailComposer(MailConfig.emailTemplateEngine());

    public static Enquiry enquiry() {
        Enquiry e = new Enquiry();
        e.setReference("EXP-2612-7K3M9Q");
        e.setIdempotencyKey(UUID.randomUUID());
        e.setEnquiryType(EnquiryType.EVENT);
        e.setFullName("Asha <b>Rao</b>");
        e.setEmail("asha.rao@example.com");
        e.setPhone("+91 98200 11111");
        e.setOrganisation("Sample Co.");
        e.setServiceSlug("corporate-events");
        e.setEventDate(LocalDate.of(2027, 3, 14));
        e.setEventLocation("Pune");
        e.setAudienceSize("200–300");
        e.setBudget("₹10–15 lakh");
        e.setMessage("Launch <script>alert('x')</script> for our partners.\nSecond line.");
        e.setConsentAt(Instant.parse("2026-12-16T08:35:00Z"));
        e.setPrivacyPolicyVersion("2026-12");
        e.setCreatedOn(Instant.parse("2026-12-16T08:35:00Z"));
        return e;
    }

    @Test // TC-3.4-01, TC-3.4-05: internal notification
    void notificationHasEveryDetailForTheTeam() {
        EmailMessage mail = composer.notification(enquiry(), List.of("team@example.com", "sales@example.com"));
        assertThat(mail.kind()).isEqualTo("notification");
        assertThat(mail.reference()).isEqualTo("EXP-2612-7K3M9Q");
        assertThat(mail.to()).containsExactly("team@example.com", "sales@example.com");
        assertThat(mail.replyTo()).isEqualTo("asha.rao@example.com");
        assertThat(mail.subject()).isEqualTo("New enquiry EXP-2612-7K3M9Q: Event enquiry");
        assertThat(mail.text()).contains("EXP-2612-7K3M9Q", "Event enquiry", "asha.rao@example.com",
                "+91 98200 11111", "Sample Co.", "Corporate Events", "14 Mar 2027", "Pune", "200–300", "₹10–15 lakh",
                "Second line.", "16 Dec 2026, 14:05 IST", "2026-12");
        assertThat(mail.html()).contains("EXP-2612-7K3M9Q", "Corporate Events", "14 Mar 2027");
    }

    @Test // TC-3.4-04: visitor text is shown as text, never as HTML
    void visitorTextIsEscapedInHtml() {
        String html = composer.notification(enquiry(), List.of("team@example.com")).html();
        assertThat(html).doesNotContain("<script>", "<b>Rao</b>")
                .contains("&lt;script&gt;", "Asha &lt;b&gt;Rao&lt;/b&gt;");
    }

    @Test // empty optional fields are left out, not shown as blank lines
    void emptyFieldsAreLeftOut() {
        Enquiry e = enquiry();
        e.setPhone(null);
        e.setBudget(null);
        EmailMessage mail = composer.notification(e, List.of("team@example.com"));
        assertThat(mail.text()).doesNotContain("Phone:", "Budget:");
        assertThat(mail.html()).doesNotContain("Phone", "Budget");
    }

    @Test // TC-3.4-05, TC-3.4-09 (R-6): acknowledgement
    void acknowledgementIsMinimal() {
        EmailMessage mail = composer.acknowledgement(enquiry());
        assertThat(mail.kind()).isEqualTo("acknowledgement");
        assertThat(mail.to()).containsExactly("asha.rao@example.com");
        assertThat(mail.replyTo()).isNull();
        assertThat(mail.subject()).isEqualTo("We have received your enquiry (EXP-2612-7K3M9Q)");
        for (String part : List.of(mail.text(), mail.html())) {
            assertThat(part).contains("EXP-2612-7K3M9Q", "info@exposphere.in", "+91 75063 83386",
                    "Shivlane, Versova, Andheri West, Mumbai-400061");
            // nothing the visitor typed is repeated, and nothing internal
            assertThat(part).doesNotContain("Launch", "script", "Asha", "Rao", "98200", "Sample Co.", "Pune",
                    "2026-12", "lakh");
        }
    }
}
