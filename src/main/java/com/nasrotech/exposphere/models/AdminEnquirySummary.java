package com.nasrotech.exposphere.models;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nasrotech.exposphere.enums.EnquiryStatus;
import com.nasrotech.exposphere.enums.EnquiryType;
import java.time.Instant;

/** One row of the admin list (X4-2): only what is needed to triage; no message, email or phone. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AdminEnquirySummary(String reference, Instant receivedAt, String fullName, String organisation,
        EnquiryType enquiryType, String serviceSlug, EnquiryStatus status, AssigneeRef assignee) {
}
