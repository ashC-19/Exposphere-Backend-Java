package com.nasrotech.exposphere.exceptions;

/** Sign-in refused. One message for every reason (wrong email, wrong password, locked, disabled): no enumeration. */
public class SignInFailedException extends RuntimeException {

    public static final String MESSAGE = "The email or password is not correct. After 5 failed attempts the account "
            + "is locked for 15 minutes.";

    public SignInFailedException() {
        super(MESSAGE);
    }
}
