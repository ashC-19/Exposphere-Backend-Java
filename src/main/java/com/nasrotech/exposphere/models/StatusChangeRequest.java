package com.nasrotech.exposphere.models;

/** Move an enquiry to another status. version = the version the user saw; reason is optional, for Closed. */
public record StatusChangeRequest(String status, Long version, String reason) {
}
