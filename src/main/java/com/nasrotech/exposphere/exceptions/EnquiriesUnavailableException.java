package com.nasrotech.exposphere.exceptions;

/** Online enquiries are switched off (ENQUIRIES_ENABLED=false). Returned as 503 ENQ_503. */
public class EnquiriesUnavailableException extends RuntimeException {

    public EnquiriesUnavailableException() {
        super("Online enquiries are not available right now");
    }
}
