package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.exceptions.EnquiriesUnavailableException;
import com.nasrotech.exposphere.exceptions.SubmittedTooFastException;
import com.nasrotech.exposphere.exceptions.TooManyEnquiriesException;
import com.nasrotech.exposphere.models.EnquiryRequest;
import com.nasrotech.exposphere.models.EnquirySubmission;
import com.nasrotech.exposphere.models.ValidatedEnquiry;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.service.EnquiryNotificationService;
import com.nasrotech.exposphere.service.EnquiryReferenceService;
import com.nasrotech.exposphere.service.EnquiryService;
import com.nasrotech.exposphere.service.PublicContentService;
import com.nasrotech.exposphere.utils.EnquiryRateLimiter;
import com.nasrotech.exposphere.utils.EnquiryReferenceGenerator;
import com.nasrotech.exposphere.utils.EnquiryValidator;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import org.modelmapper.ModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Stores enquiries. Not @Transactional on purpose: saveAndFlush commits in its own transaction, so once it returns
 * the enquiry is safely stored (follow-up work such as emails can rely on that). Logs only the reference, never
 * personal data or the client address (X3-1). Only stored enquiries and spam attempts count towards the rate limit,
 * so a person correcting mistakes is never blocked.
 */
@Service
public class EnquiryServiceImpl implements EnquiryService {

    private static final Logger log = LoggerFactory.getLogger(EnquiryServiceImpl.class);

    private final AppProperties props;
    private final EnquiryValidator validator;
    private final EnquiryRepository repository;
    private final EnquiryReferenceService referenceService;
    private final ModelMapper modelMapper;
    private final Clock clock;
    private final EnquiryRateLimiter rateLimiter;
    private final EnquiryReferenceGenerator referenceGenerator;
    private final EnquiryNotificationService notifications;
    private final PublicContentService content;

    public EnquiryServiceImpl(AppProperties props, EnquiryValidator validator, EnquiryRepository repository,
            EnquiryReferenceService referenceService, ModelMapper modelMapper, Clock clock,
            EnquiryRateLimiter rateLimiter, EnquiryReferenceGenerator referenceGenerator,
            EnquiryNotificationService notifications, PublicContentService content) {
        this.props = props;
        this.validator = validator;
        this.repository = repository;
        this.referenceService = referenceService;
        this.modelMapper = modelMapper;
        this.clock = clock;
        this.rateLimiter = rateLimiter;
        this.referenceGenerator = referenceGenerator;
        this.notifications = notifications;
        this.content = content;
    }

    @Override
    public EnquirySubmission submit(EnquiryRequest request, String clientAddress) {
        AppProperties.Enquiries settings = props.getEnquiries();
        if (!settings.isEnabled()) {
            throw new EnquiriesUnavailableException();
        }
        Optional<Duration> wait = rateLimiter.retryAfter(clientAddress);
        if (wait.isPresent()) {
            log.warn("Enquiry rate limit reached");
            throw new TooManyEnquiriesException(wait.get());
        }
        if (request.getWebsite() != null && !request.getWebsite().isBlank()) {
            // A bot filled the hidden field: answer as if accepted so it learns nothing; store and send nothing.
            rateLimiter.record(clientAddress);
            log.warn("Spam dropped (honeypot)");
            return new EnquirySubmission(referenceGenerator.next(), false);
        }
        Long fillTime = request.getFillTimeMs();
        if (fillTime == null || fillTime < settings.getMinFillTimeMs()) {
            rateLimiter.record(clientAddress);
            log.info("Enquiry sent too fast; visitor asked to send again");
            throw new SubmittedTooFastException();
        }
        ValidatedEnquiry data = validator.validate(request);
        if (data.getContextProject() != null && !content.isPublishedProject(data.getContextProject())) {
            data.setContextProject(null); // unknown or unpublished case study: ignored, not an error (5.6)
        }

        Optional<Enquiry> existing = repository.findByIdempotencyKey(data.getIdempotencyKey());
        if (existing.isPresent()) {
            return duplicate(existing.get());
        }

        Enquiry enquiry = modelMapper.map(data, Enquiry.class);
        enquiry.setReference(referenceService.nextFreeReference());
        enquiry.setConsentAt(clock.instant());
        enquiry.setPrivacyPolicyVersion(props.getEnquiries().getPrivacyPolicyVersion());
        try {
            repository.saveAndFlush(enquiry);
        } catch (DataIntegrityViolationException e) {
            // Two identical requests at the same moment: the other one won, so answer with its reference.
            Optional<Enquiry> winner = repository.findByIdempotencyKey(data.getIdempotencyKey());
            if (winner.isPresent()) {
                return duplicate(winner.get());
            }
            throw e;
        }
        rateLimiter.record(clientAddress);
        log.info("Enquiry {} stored ({})", enquiry.getReference(), enquiry.getEnquiryType());
        try {
            notifications.enquiryStored(enquiry); // background; the enquiry is already committed (3.4)
        } catch (RuntimeException e) {
            log.warn("Emails for {} could not be queued ({})", enquiry.getReference(), e.getClass().getSimpleName());
        }
        return new EnquirySubmission(enquiry.getReference(), false);
    }

    private EnquirySubmission duplicate(Enquiry enquiry) {
        log.info("Enquiry {} received again (same idempotency key); not stored twice", enquiry.getReference());
        return new EnquirySubmission(enquiry.getReference(), true);
    }
}
