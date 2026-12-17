package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Signed preview links (Q-5.2-4): one project, valid for a short time (30 minutes), HMAC-SHA256 signed. The website
 * never holds a staff session or this secret; it only passes the token on.
 */
@Component
public class PreviewTokens {

    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final byte[] secret;
    private final Clock clock;
    private final int minutes;

    public PreviewTokens(AppProperties props, Clock clock) {
        String configured = props.getContent().getPreviewSecret();
        if (configured == null || configured.isBlank()) {
            this.secret = new byte[32];
            new SecureRandom().nextBytes(this.secret);
        } else {
            this.secret = configured.getBytes(StandardCharsets.UTF_8);
        }
        this.clock = clock;
        this.minutes = props.getContent().getPreviewMinutes();
    }

    public Instant defaultExpiry() {
        return clock.instant().plusSeconds(minutes * 60L);
    }

    public String issue(long projectId, Instant expires) {
        String payload = "project:" + projectId + ":" + expires.getEpochSecond();
        return ENCODER.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "." + ENCODER.encodeToString(sign(payload));
    }

    /** The project id when the token is genuine and not expired. */
    public Optional<Long> verify(String token) {
        if (token == null || token.length() > 300) {
            return Optional.empty();
        }
        int dot = token.indexOf('.');
        if (dot <= 0) {
            return Optional.empty();
        }
        try {
            String payload = new String(DECODER.decode(token.substring(0, dot)), StandardCharsets.UTF_8);
            byte[] signature = DECODER.decode(token.substring(dot + 1));
            if (!MessageDigest.isEqual(signature, sign(payload))) {
                return Optional.empty();
            }
            String[] parts = payload.split(":");
            if (parts.length != 3 || !parts[0].equals("project")) {
                return Optional.empty();
            }
            if (clock.instant().getEpochSecond() >= Long.parseLong(parts[2])) {
                return Optional.empty();
            }
            return Optional.of(Long.parseLong(parts[1]));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
