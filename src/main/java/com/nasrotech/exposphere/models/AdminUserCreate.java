package com.nasrotech.exposphere.models;

/** Add a staff account (ADMIN). A temporary password is generated and shown once. */
public record AdminUserCreate(String email, String displayName, String role) {
}
