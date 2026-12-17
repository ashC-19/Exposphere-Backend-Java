package com.nasrotech.exposphere.models;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nasrotech.exposphere.enums.EnquiryStatus;
import com.nasrotech.exposphere.enums.EnquiryType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Everything about one enquiry for staff (4.2): fields, consent, email status, workflow, history and notes. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AdminEnquiryDetail(
        String reference,
        Instant receivedAt,
        EnquiryStatus status,
        long version,
        List<EnquiryStatus> allowedNextStatuses,
        String closedReason,
        AssigneeRef assignee,
        EnquiryType enquiryType,
        String fullName,
        String email,
        String phone,
        String organisation,
        String serviceSlug,
        LocalDate eventDate,
        String eventLocation,
        String audienceSize,
        String budget,
        LocalDate proposalDeadline,
        String projectReference,
        String partnershipType,
        ContextProject contextProject,
        String message,
        Instant consentAt,
        String privacyPolicyVersion,
        Instant notifiedAt,
        Instant acknowledgedAt,
        List<History> history,
        List<Note> notes) {

    /** The case study the enquiry started from (5.6); title while the project still exists. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ContextProject(String slug, String title) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record History(Instant at, String actor, String kind, String from, String to, String note) {
    }

    public record Note(Long id, Instant at, String author, String body) {
    }
}
