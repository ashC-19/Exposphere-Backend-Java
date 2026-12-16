package com.nasrotech.exposphere.security;

import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.enums.AdminRole;
import java.io.Serializable;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * The signed-in staff member, kept in the server-side session (4.1). Never holds the password hash.
 * With a temporary password the only authority is {@link #PASSWORD_CHANGE_REQUIRED}, so every admin endpoint is
 * closed until the password is changed (TC-4.1-09).
 */
public record AdminPrincipal(Long id, String email, String displayName, AdminRole role, boolean mustChangePassword)
        implements Serializable {

    public static final String PASSWORD_CHANGE_REQUIRED = "ROLE_PASSWORD_CHANGE_REQUIRED";

    public static AdminPrincipal of(AdminUser user) {
        return new AdminPrincipal(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole(),
                user.isMustChangePassword());
    }

    public List<GrantedAuthority> authorities() {
        String authority = mustChangePassword ? PASSWORD_CHANGE_REQUIRED : "ROLE_" + role.name();
        return List.of(new SimpleGrantedAuthority(authority));
    }

    /** Never print the email: log lines use the id only. */
    @Override
    public String toString() {
        return "AdminPrincipal[id=" + id + ", role=" + role + "]";
    }
}
