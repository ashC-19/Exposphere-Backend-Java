package com.nasrotech.exposphere.exceptions;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** One or more enquiry fields are invalid. Carries field → message for the visitor; never the values. */
public class EnquiryValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public EnquiryValidationException(Map<String, String> fieldErrors) {
        super("Enquiry validation failed on " + fieldErrors.keySet());
        this.fieldErrors = Collections.unmodifiableMap(new LinkedHashMap<>(fieldErrors));
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
