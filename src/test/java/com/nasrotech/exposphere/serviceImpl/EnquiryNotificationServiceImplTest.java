package com.nasrotech.exposphere.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.config.MailConfig;
import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.models.EmailMessage;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.service.EnquiryMailer;
import com.nasrotech.exposphere.utils.EnquiryEmailComposer;
import com.nasrotech.exposphere.utils.EnquiryEmailComposerTest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;

/** Sub-module 3.4: sending both emails and recording the outcome (TC-3.4-01, 03, 07). */
@ExtendWith(OutputCaptureExtension.class)
class EnquiryNotificationServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-16T08:40:00Z");

    private final EnquiryMailer mailer = mock(EnquiryMailer.class);
    private final EnquiryRepository repository = mock(EnquiryRepository.class);
    private final AppProperties props = new AppProperties();
    private final EnquiryNotificationServiceImpl service;

    EnquiryNotificationServiceImplTest() {
        props.getMail().setNotifyTo(List.of("team@example.com"));
        service = new EnquiryNotificationServiceImpl(mailer, new EnquiryEmailComposer(MailConfig.emailTemplateEngine()),
                repository, props, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Enquiry stored() {
        Enquiry e = EnquiryEmailComposerTest.enquiry();
        e.setId(42L);
        return e;
    }

    @Test // TC-3.4-01: both emails, both outcomes recorded
    void sendsBothAndRecordsTheTimes() {
        when(mailer.send(any())).thenReturn(true);
        service.enquiryStored(stored());
        verify(mailer).send(argThat(m -> m.kind().equals("notification") && m.to().equals(List.of("team@example.com"))));
        verify(mailer).send(argThat(m -> m.kind().equals("acknowledgement")));
        verify(repository).markNotified(42L, NOW);
        verify(repository).markAcknowledged(42L, NOW);
    }

    @Test // TC-3.4-03: a failure is logged by reference only and leaves the time empty
    void failureIsLoggedByReferenceOnly(CapturedOutput output) {
        when(mailer.send(argThat(m -> m != null && m.kind().equals("notification"))))
                .thenThrow(new MailSendException("535 auth failed for asha.rao@example.com"));
        when(mailer.send(argThat(m -> m != null && m.kind().equals("acknowledgement")))).thenReturn(true);
        service.enquiryStored(stored());
        verify(repository, never()).markNotified(anyLong(), any());
        verify(repository).markAcknowledged(42L, NOW); // one failing does not stop the other
        assertThat(output.getAll())
                .contains("Notification email for EXP-2612-7K3M9Q failed (MailSendException)")
                .doesNotContain("asha.rao", "535");
    }

    @Test // TC-3.4-07: in development nothing is delivered, so nothing is recorded as sent
    void notDeliveredInDevelopmentIsNotRecorded() {
        when(mailer.send(any())).thenReturn(false);
        service.enquiryStored(stored());
        verify(mailer, times(2)).send(any());
        verify(repository, never()).markNotified(anyLong(), any());
        verify(repository, never()).markAcknowledged(anyLong(), any());
    }

    @Test // TC-3.4-07: development without recipients still shows that a notification would have gone out
    void developmentWithoutRecipientsStillLogsTheNotification() {
        props.getMail().setNotifyTo(List.of());
        when(mailer.send(any())).thenReturn(false);
        service.enquiryStored(stored());
        verify(mailer).send(argThat(m -> m.kind().equals("notification") && m.to().isEmpty()));
    }

    @Test // TC-3.4-08 related: real sending without recipients → notification skipped with a warning, not a crash
    void missingRecipientsSkipTheNotification(CapturedOutput output) {
        props.getMail().setEnabled(true);
        props.getMail().setNotifyTo(List.of());
        when(mailer.send(any())).thenReturn(true);
        service.enquiryStored(stored());
        verify(mailer, never()).send(argThat(m -> m.kind().equals("notification")));
        verify(repository).markAcknowledged(eq(42L), any());
        assertThat(output.getAll()).contains("No ENQUIRY_NOTIFY_TO recipients; notification for EXP-2612-7K3M9Q not sent");
    }

    @Test // TC-4.2-07: staff resend; a delivered email updates acknowledged_at
    void resendRecordsTheTimeWhenDelivered() {
        when(mailer.send(any())).thenReturn(true);
        assertThat(service.resendAcknowledgement(stored()))
                .isEqualTo(com.nasrotech.exposphere.service.EnquiryNotificationService.Delivery.SENT);
        verify(mailer).send(argThat(m -> m.kind().equals("acknowledgement")));
        verify(repository).markAcknowledged(42L, NOW);
    }

    @Test // TC-4.2-07: development mode and failures record nothing
    void resendInDevelopmentOrOnFailureRecordsNothing() {
        when(mailer.send(any())).thenReturn(false);
        assertThat(service.resendAcknowledgement(stored()))
                .isEqualTo(com.nasrotech.exposphere.service.EnquiryNotificationService.Delivery.DEVELOPMENT_MODE);
        when(mailer.send(any())).thenThrow(new IllegalStateException("smtp down"));
        assertThat(service.resendAcknowledgement(stored()))
                .isEqualTo(com.nasrotech.exposphere.service.EnquiryNotificationService.Delivery.FAILED);
        verify(repository, org.mockito.Mockito.never()).markAcknowledged(any(), any());
    }
}
