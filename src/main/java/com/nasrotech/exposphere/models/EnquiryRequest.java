package com.nasrotech.exposphere.models;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/**
 * The Contact form as sent by the website. Everything is text so that each value can be checked and reported with
 * the form's own message (EnquiryValidator); unknown properties are refused (rejectUnknownProperty). Contains personal data: never log it.
 */
@Getter
@Setter
@Schema(name = "EnquiryRequest", description = "An enquiry from the website's Contact form")
public class EnquiryRequest {

    @Schema(description = "event, proposal, existing-project, partnership or general", example = "event",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String enquiryType;

    @Schema(description = "2–100 characters", example = "Asha Rao", requiredMode = Schema.RequiredMode.REQUIRED)
    private String fullName;

    @Schema(description = "Up to 254 characters", example = "asha@example.com", requiredMode = Schema.RequiredMode.REQUIRED)
    private String email;

    @Schema(description = "Optional; digits, spaces, + - ( ); 7–15 digits", example = "+91 98200 00000")
    private String phone;

    @Schema(description = "Optional (required for partnership); up to 150 characters", example = "Sample Co.")
    private String organisation;

    @Schema(description = "Event and proposal only; one of the 8 service slugs, unknown values are ignored",
            example = "corporate-events")
    private String service;

    @Schema(description = "Event only; YYYY-MM-DD, today or later (India time)", example = "2027-03-14")
    private String eventDate;

    @Schema(description = "Event only; up to 150 characters", example = "Mumbai")
    private String eventLocation;

    @Schema(description = "Event only; free text, up to 150 characters", example = "200–300")
    private String audienceSize;

    @Schema(description = "Event and proposal only; free text, up to 150 characters", example = "₹10–15 lakh")
    private String budget;

    @Schema(description = "Proposal only; YYYY-MM-DD, today or later (India time)", example = "2027-01-31")
    private String proposalDeadline;

    @Schema(description = "Existing project only; up to 150 characters")
    private String projectReference;

    @Schema(description = "Partnership only; up to 150 characters")
    private String partnershipType;

    @Schema(description = "Optional, any type: slug of the published case study the visitor came from (5.6). "
            + "Kept only for a published project; anything else is ignored, never an error", example = "sample-summit")
    private String contextProject;

    @Schema(description = "10–2,000 characters", requiredMode = Schema.RequiredMode.REQUIRED)
    private String message;

    @Schema(description = "A random UUID created once per enquiry by the form and kept across retries; "
            + "the same key returns the original reference instead of storing twice",
            example = "3f2b8c1e-7d4a-4c55-9a8e-2f0c6b1d9e77", requiredMode = Schema.RequiredMode.REQUIRED)
    private String idempotencyKey;

    @Schema(description = "Must be true: the visitor agrees to the Privacy Policy", example = "true",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean consent;

    @Schema(description = "Spam trap: a hidden field people never see. Must be empty; when filled the enquiry is "
            + "quietly dropped (3.3)", example = "")
    private String website;

    @Schema(description = "How long the form was open before sending, in milliseconds. Under 3,000 the visitor is "
            + "asked to send again (3.3)", example = "45000", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long fillTimeMs;

    /**
     * Refuses any property not declared above (e.g. a client-chosen privacyPolicyVersion, R-3). The application
     * otherwise ignores unknown JSON properties, so this is explicit. Becomes 400 REQ_001.
     */
    @JsonAnySetter
    void rejectUnknownProperty(String name, Object value) {
        throw new IllegalArgumentException("Unknown property");
    }
}
