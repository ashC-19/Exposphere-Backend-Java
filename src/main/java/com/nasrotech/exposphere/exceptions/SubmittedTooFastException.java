package com.nasrotech.exposphere.exceptions;

/** The form was sent faster than a person can fill it in (R-2); the visitor is asked to send again. */
public class SubmittedTooFastException extends RuntimeException {

    public SubmittedTooFastException() {
        super("Please take a moment to check your details, then send your enquiry again.");
    }
}
