package com.nasrotech.exposphere.models;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Change the signed-in user's password")
public record ChangePasswordRequest(String currentPassword, String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[...]";
    }
}
