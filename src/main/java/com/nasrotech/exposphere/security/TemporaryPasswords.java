package com.nasrotech.exposphere.security;

import java.security.SecureRandom;

/**
 * Random temporary passwords for new and reset accounts (4.2): 20 characters from an alphabet without look-alike
 * characters, grouped in fours for reading aloud. Shown once to the ADMIN; must be changed at the first sign-in.
 */
public final class TemporaryPasswords {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private TemporaryPasswords() {}

    public static String generate() {
        StringBuilder out = new StringBuilder();
        for (int group = 0; group < 4; group++) {
            if (group > 0) {
                out.append('-');
            }
            for (int i = 0; i < 5; i++) {
                out.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
            }
        }
        return out.toString();
    }
}
