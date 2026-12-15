package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.models.EnquiryRequest;
import com.nasrotech.exposphere.models.EnquirySubmission;

/** Receives enquiries from the public Contact form. */
public interface EnquiryService {

    /**
     * Validates and stores an enquiry, or returns the original reference when the same idempotency key was already
     * stored. Throws EnquiriesUnavailableException when enquiries are switched off and
     * EnquiryValidationException when a field is invalid, TooManyEnquiriesException when the address is over its limit
     * and SubmittedTooFastException when the form was sent too quickly. A filled honeypot gets a normal-looking answer
     * and nothing is stored.
     *
     * @param clientAddress the connection's address, only for the in-memory rate limit; never stored or logged
     */
    EnquirySubmission submit(EnquiryRequest request, String clientAddress);
}
