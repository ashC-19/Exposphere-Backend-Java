package com.nasrotech.exposphere.exceptions;

import java.time.Duration;

/** Too many failed sign-ins from one network address; returned as 429 with Retry-After. */
public class TooManySignInsException extends RuntimeException {

    private final Duration retryAfter;

    public TooManySignInsException(Duration retryAfter) {
        super("Sign-in rate limit reached");
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
