package com.nasrotech.exposphere.models;

/** Editable details of a media item; {@code version} is the one last seen (409 when someone changed it since). */
public record MediaAssetUpdate(String altText, String caption, String credit, Boolean stock, Long version) {
}
