package com.nasrotech.exposphere.models;

/** The CSRF token of the caller's session and the header to send it in with every change. */
public record CsrfTokenResponse(String token, String headerName) {
}
