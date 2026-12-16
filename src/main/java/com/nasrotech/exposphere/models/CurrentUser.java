package com.nasrotech.exposphere.models;

import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.security.AdminPrincipal;

/** The signed-in user as the admin app sees it. Never the password hash. */
public record CurrentUser(Long id, String email, String displayName, AdminRole role, boolean mustChangePassword) {

    public static CurrentUser of(AdminPrincipal principal) {
        return new CurrentUser(principal.id(), principal.email(), principal.displayName(), principal.role(),
                principal.mustChangePassword());
    }
}
