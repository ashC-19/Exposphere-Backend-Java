package com.nasrotech.exposphere.security;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.utils.EnquiryRateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

/**
 * Failed sign-ins per network address (4.1), reusing the Phase 3 limiter (salted hashes, no addresses kept).
 * Only failures are counted, so staff who sign in correctly are never slowed down.
 */
public class SignInRateLimiter {

    private final EnquiryRateLimiter limiter;

    public SignInRateLimiter(Clock clock, AppProperties props) {
        AppProperties.Security security = props.getSecurity();
        this.limiter = new EnquiryRateLimiter(clock, security.getSignInLimitPerTenMinutes(), Duration.ofMinutes(10),
                security.getSignInLimitPerDay(), Duration.ofDays(1));
    }

    public Optional<Duration> retryAfter(String address) {
        return limiter.retryAfter(address);
    }

    public void recordFailure(String address) {
        limiter.record(address);
    }
}
