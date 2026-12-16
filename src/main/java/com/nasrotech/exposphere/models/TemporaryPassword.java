package com.nasrotech.exposphere.models;

/** A new temporary password after a reset, shown once. */
public record TemporaryPassword(String temporaryPassword) {

    @Override
    public String toString() {
        return "TemporaryPassword[...]";
    }
}
