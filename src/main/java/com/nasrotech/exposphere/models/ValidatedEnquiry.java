package com.nasrotech.exposphere.models;

import com.nasrotech.exposphere.enums.EnquiryType;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/**
 * An enquiry after validation: trimmed, typed, only the fields of its type, blanks as null. Property names match
 * the Enquiry entity so ModelMapper (STRICT) copies it one to one.
 */
@Getter
@Setter
public class ValidatedEnquiry {
    private EnquiryType enquiryType;
    private String fullName;
    private String email;
    private String phone;
    private String organisation;
    private String serviceSlug;
    private LocalDate eventDate;
    private String eventLocation;
    private String audienceSize;
    private String budget;
    private LocalDate proposalDeadline;
    private String projectReference;
    private String partnershipType;
    private String message;
    private UUID idempotencyKey;
}
