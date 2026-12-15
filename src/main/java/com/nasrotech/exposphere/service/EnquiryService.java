package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.models.EnquiryRequest;
import com.nasrotech.exposphere.models.EnquirySubmission;

/** Receives enquiries from the public Contact form. */
public interface EnquiryService {

    /**
     * Validates and stores an enquiry, or returns the original reference when the same idempotency key was already
     * stored. Throws EnquiriesUnavailableException when enquiries are switched off and
     * EnquiryValidationException when a field is invalid.
     */
    EnquirySubmission submit(EnquiryRequest request);
}
