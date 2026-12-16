package com.nasrotech.exposphere.models;

import io.swagger.v3.oas.annotations.media.Schema;

/** Sign-in form. Checked by the service, not by bean validation, so the password is never echoed in an error. */
@Schema(description = "Staff sign-in")
public record LoginRequest(String email, String password) {

    @Override
    public String toString() {
        return "LoginRequest[...]";
    }
}
