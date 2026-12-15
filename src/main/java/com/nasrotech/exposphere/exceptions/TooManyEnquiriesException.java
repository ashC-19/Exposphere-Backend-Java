package com.nasrotech.exposphere.exceptions;

import java.time.Duration;

/** The visitor's address has sent the allowed number of enquiries; returned as 429 with Retry-After. */
public class TooManyEnquiriesException extends RuntimeException {

    private final Duration retryAfter;

    public TooManyEnquiriesException(Duration retryAfter) {
        super("Enquiry rate limit reached");
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
