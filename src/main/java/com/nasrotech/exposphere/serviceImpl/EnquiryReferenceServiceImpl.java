package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.service.EnquiryReferenceService;
import com.nasrotech.exposphere.utils.EnquiryReferenceGenerator;
import org.springframework.stereotype.Service;

/**
 * Generates a reference and checks it is free, trying again on a clash. With 32^6 (about a billion) combinations
 * per month a clash is very unlikely; the unique constraint on enquiries.reference stays the final guard.
 */
@Service
public class EnquiryReferenceServiceImpl implements EnquiryReferenceService {

    static final int MAX_ATTEMPTS = 5;

    private final EnquiryReferenceGenerator generator;
    private final EnquiryRepository repository;

    public EnquiryReferenceServiceImpl(EnquiryReferenceGenerator generator, EnquiryRepository repository) {
        this.generator = generator;
        this.repository = repository;
    }

    @Override
    public String nextFreeReference() {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String reference = generator.next();
            if (!repository.existsByReference(reference)) {
                return reference;
            }
        }
        throw new IllegalStateException("No free enquiry reference after " + MAX_ATTEMPTS + " attempts");
    }
}
