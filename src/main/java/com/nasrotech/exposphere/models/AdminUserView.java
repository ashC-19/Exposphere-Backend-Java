package com.nasrotech.exposphere.models;

import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import java.time.Instant;

/** A staff account for the users screen (ADMIN). Never the password hash. */
public record AdminUserView(Long id, String email, String displayName, AdminRole role, boolean enabled,
        boolean mustChangePassword, Instant lastSignInAt, Instant lockedUntil, long version) {

    public static AdminUserView of(AdminUser user) {
        return new AdminUserView(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole(),
                user.isEnabled(), user.isMustChangePassword(), user.getLastSignInAt(), user.getLockedUntil(),
                user.getVersion());
    }
}
