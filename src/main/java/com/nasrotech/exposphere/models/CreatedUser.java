package com.nasrotech.exposphere.models;

/** A new account and its temporary password, shown once to the ADMIN to pass on; never stored or logged. */
public record CreatedUser(AdminUserView user, String temporaryPassword) {

    @Override
    public String toString() {
        return "CreatedUser[user=" + user.id() + "]";
    }
}
