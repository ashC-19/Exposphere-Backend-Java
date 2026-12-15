package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.exceptions.EnquiriesUnavailableException;
import com.nasrotech.exposphere.models.EnquiryRequest;
import com.nasrotech.exposphere.models.EnquirySubmission;
import com.nasrotech.exposphere.models.ValidatedEnquiry;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.service.EnquiryReferenceService;
import com.nasrotech.exposphere.service.EnquiryService;
import com.nasrotech.exposphere.utils.EnquiryValidator;
import java.time.Clock;
import java.util.Optional;
import org.modelmapper.ModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Stores enquiries. Not @Transactional on purpose: saveAndFlush commits in its own transaction, so once it returns
 * the enquiry is safely stored (follow-up work such as emails can rely on that). Logs only the reference (X3-1).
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

    public EnquiryServiceImpl(AppProperties props, EnquiryValidator validator, EnquiryRepository repository,
            EnquiryReferenceService referenceService, ModelMapper modelMapper, Clock clock) {
        this.props = props;
        this.validator = validator;
        this.repository = repository;
        this.referenceService = referenceService;
        this.modelMapper = modelMapper;
        this.clock = clock;
    }

    @Override
    public EnquirySubmission submit(EnquiryRequest request) {
        if (!props.getEnquiries().isEnabled()) {
            throw new EnquiriesUnavailableException();
        }
        ValidatedEnquiry data = validator.validate(request);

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
        log.info("Enquiry {} stored ({})", enquiry.getReference(), enquiry.getEnquiryType());
        return new EnquirySubmission(enquiry.getReference(), false);
    }

    private EnquirySubmission duplicate(Enquiry enquiry) {
        log.info("Enquiry {} received again (same idempotency key); not stored twice", enquiry.getReference());
        return new EnquirySubmission(enquiry.getReference(), true);
    }
}
