package com.nasrotech.exposphere.security;

/** Where the create-admin command reads the new password from; never from a file or a command-line argument. */
@FunctionalInterface
public interface PasswordInput {

    /** The password, or null when none can be read. Throws IllegalStateException with a message to show. */
    char[] read(String prompt);
}
