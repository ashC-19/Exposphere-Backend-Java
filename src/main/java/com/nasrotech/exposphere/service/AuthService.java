package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.security.AdminPrincipal;

/** Staff sign-in, sign-out and password change (4.1). */
public interface AuthService {

    /** Checks the credentials, applies lockout and the address limit; returns the user or throws. */
    AdminPrincipal signIn(String email, String password, String remoteAddress);

    void signOut(AdminPrincipal principal);

    /** Changes the password after checking the current one and the rules; clears a temporary password. */
    AdminPrincipal changePassword(Long userId, String currentPassword, String newPassword);
}
