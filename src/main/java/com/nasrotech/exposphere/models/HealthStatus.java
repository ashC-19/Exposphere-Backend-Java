package com.nasrotech.exposphere.models;

import com.fasterxml.jackson.annotation.JsonIgnore;

import io.swagger.v3.oas.annotations.media.Schema;

/** Payload of the health endpoint. Deliberately carries nothing but the two statuses. */
@Schema(description = "Application health")
public record HealthStatus(
        @Schema(description = "UP when the application and its database are available", example = "UP") String status,
        @Schema(description = "UP when the database answers", example = "UP") String database) {

    public static final String UP = "UP";
    public static final String DOWN = "DOWN";

    @JsonIgnore
    public boolean isUp() {
        return UP.equals(status);
    }
}
