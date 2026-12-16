package com.nasrotech.exposphere.models;

/** Change a staff account (ADMIN). Null fields are left as they are; version = the version the ADMIN saw. */
public record AdminUserUpdate(String displayName, String role, Boolean enabled, Long version) {
}
