package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.models.EmailMessage;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.service.EnquiryMailer;
import com.nasrotech.exposphere.service.EnquiryNotificationService;
import com.nasrotech.exposphere.utils.EnquiryEmailComposer;
import java.time.Clock;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;

/**
 * Sends both enquiry emails in the background (3.4). Each is sent on its own: one failing never stops the other, and
 * the enquiry is already safely stored. Delivered emails are recorded in notified_at / acknowledged_at; failures are
 * logged by reference and exception type only (never addresses or server replies, which may contain them).
 */
public class EnquiryNotificationServiceImpl implements EnquiryNotificationService {

    private static final Logger log = LoggerFactory.getLogger(EnquiryNotificationServiceImpl.class);

    private final EnquiryMailer mailer;
    private final EnquiryEmailComposer composer;
    private final EnquiryRepository repository;
    private final AppProperties props;
    private final Clock clock;

    public EnquiryNotificationServiceImpl(EnquiryMailer mailer, EnquiryEmailComposer composer,
            EnquiryRepository repository, AppProperties props, Clock clock) {
        this.mailer = mailer;
        this.composer = composer;
        this.repository = repository;
        this.props = props;
        this.clock = clock;
    }

    @Async
    @Override
    public void enquiryStored(Enquiry enquiry) {
        String reference = enquiry.getReference();
        List<String> team = props.getMail().getNotifyTo();
        if ((team == null || team.isEmpty()) && props.getMail().isEnabled()) {
            log.warn("No ENQUIRY_NOTIFY_TO recipients; notification for {} not sent", reference);
        } else if (send("Notification", reference, () -> composer.notification(enquiry, team == null ? List.of() : team))) {
            // In development (mail off) recipients are optional: the log still shows the notification.
            repository.markNotified(enquiry.getId(), clock.instant());
        }
        if (send("Acknowledgement", reference, () -> composer.acknowledgement(enquiry))) {
            repository.markAcknowledged(enquiry.getId(), clock.instant());
        }
    }

    @Override
    public Delivery resendAcknowledgement(Enquiry enquiry) {
        try {
            if (mailer.send(composer.acknowledgement(enquiry))) {
                repository.markAcknowledged(enquiry.getId(), clock.instant());
                return Delivery.SENT;
            }
            return Delivery.DEVELOPMENT_MODE;
        } catch (RuntimeException e) {
            log.warn("Acknowledgement email for {} failed ({})", enquiry.getReference(), e.getClass().getSimpleName());
            return Delivery.FAILED;
        }
    }

    private boolean send(String kind, String reference, Supplier<EmailMessage> message) {
        try {
            return mailer.send(message.get());
        } catch (RuntimeException e) {
            log.warn("{} email for {} failed ({})", kind, reference, e.getClass().getSimpleName());
            return false;
        }
    }
}
