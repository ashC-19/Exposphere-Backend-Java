package com.nasrotech.exposphere.models;

/** Assign an enquiry to an active user, or unassign it with userId null. */
public record AssigneeRequest(Long userId, Long version) {
}
