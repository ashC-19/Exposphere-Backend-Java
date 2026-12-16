package com.nasrotech.exposphere.security;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Password rules for staff accounts (4.1): 12 to 64 characters (BCrypt reads at most 72 bytes), not a common or
 * trivially simple password, and not containing the email name. Messages are shown to the user as they are.
 */
@Component
public class PasswordPolicy {

    static final int MIN = 12;
    static final int MAX = 64;
    static final int MAX_BYTES = 72;

    /** Common words and keyboard runs; checked after removing symbols and leading/trailing digits. */
    private static final Set<String> COMMON = Set.of("password", "passw0rd", "passwort", "qwerty", "qwertyuiop",
            "qwertyuiopasdf", "asdfghjkl", "asdfgh", "zxcvbnm", "iloveyou", "letmein", "welcome", "admin",
            "administrator", "exposphere", "exposphereevents", "changeme", "secret", "login", "master", "monkey",
            "dragon", "sunshine", "football", "cricket", "baseball", "abc", "abcdef", "abcdefgh", "abcdefghijkl",
            "india", "mumbai", "trustno", "superman", "batman", "princess", "starwars", "whatever", "default",
            "temporary", "temppassword", "newpassword", "mypassword", "test", "testing", "guest", "user");

    /** The first problem with the password, or empty when it is acceptable. */
    public Optional<String> problem(String password, String email) {
        if (password == null || password.length() < MIN) {
            return Optional.of("Use at least 12 characters.");
        }
        if (password.length() > MAX || password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return Optional.of("Use at most 64 characters.");
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (containsEmailName(lower, email)) {
            return Optional.of("Do not use your email address in the password.");
        }
        if (isCommonOrSimple(lower)) {
            return Optional.of("This password is too common or too simple. Choose another.");
        }
        return Optional.empty();
    }

    private static boolean containsEmailName(String lowerPassword, String email) {
        if (email == null || !email.contains("@")) {
            return false;
        }
        String local = email.substring(0, email.indexOf('@')).toLowerCase(Locale.ROOT);
        if (local.length() >= 4 && lowerPassword.contains(local)) {
            return true;
        }
        for (String part : local.split("[._+-]")) {
            if (part.length() >= 4 && lowerPassword.contains(part)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCommonOrSimple(String lower) {
        if (lower.chars().distinct().count() < 4) {
            return true;
        }
        String letters = lower.replaceAll("[^a-z0-9]", "").replaceAll("^[0-9]+|[0-9]+$", "");
        return letters.isEmpty() || COMMON.contains(letters);
    }
}
