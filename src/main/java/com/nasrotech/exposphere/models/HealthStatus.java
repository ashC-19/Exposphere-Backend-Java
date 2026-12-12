package com.nasrotech.exposphere.models;

import io.swagger.v3.oas.annotations.media.Schema;

/** Payload of the health endpoint. Deliberately carries nothing but the status. */
@Schema(description = "Application health")
public record HealthStatus(
        @Schema(description = "UP when the application is running", example = "UP") String status) {

    public static final String UP = "UP";
}
