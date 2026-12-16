package com.nasrotech.exposphere.models;

/** Answer to a successful sign-in: the user and the new CSRF token for this session. */
public record SignInResult(CurrentUser user, String csrfToken) {
}
