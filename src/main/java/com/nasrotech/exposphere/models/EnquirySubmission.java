package com.nasrotech.exposphere.models;

import io.swagger.v3.oas.annotations.media.Schema;

/** The answer to a submitted enquiry. */
@Schema(name = "EnquirySubmission")
public record EnquirySubmission(
        @Schema(description = "The enquiry reference to quote", example = "EXP-2612-7K3M9Q") String reference,
        @Schema(description = "true when this enquiry was already received (same idempotency key)") boolean duplicate) {
}
