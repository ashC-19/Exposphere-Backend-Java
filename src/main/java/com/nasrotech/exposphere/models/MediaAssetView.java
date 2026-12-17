package com.nasrotech.exposphere.models;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/** A media library item for staff (5.1). {@code url} is relative to the API's base URL. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MediaAssetView(Long id, String key, String url, String contentType, long bytes, int width, int height,
        String altText, String caption, String credit, boolean stock, boolean placeholder, String originalName,
        String uploadedBy, Instant uploadedAt, long version) {
}
