package com.nasrotech.exposphere.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** TC-4.1-09: password rules for admin accounts. */
class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy();

    @Test
    void goodPassphrasesPass() {
        assertThat(policy.problem("Correct-Horse-Battery-42", "asha@example.com")).isEmpty();
        assertThat(policy.problem("a long sentence that is easy to remember", "asha@example.com")).isEmpty();
    }

    @Test
    void shortPasswordsFail() {
        assertThat(policy.problem("Short-pass1", "asha@example.com")).contains("Use at least 12 characters.");
        assertThat(policy.problem("", "asha@example.com")).contains("Use at least 12 characters.");
        assertThat(policy.problem(null, "asha@example.com")).contains("Use at least 12 characters.");
    }

    @Test
    void passwordsLongerThanBcryptCanHoldFail() {
        assertThat(policy.problem("x".repeat(65), "asha@example.com")).contains("Use at most 64 characters.");
        // 30 characters but 90 bytes: BCrypt only reads 72 bytes
        assertThat(policy.problem("€".repeat(30), "asha@example.com")).contains("Use at most 64 characters.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"password1234", "PASSWORD1234", "qwertyuiop123", "123456789012", "iloveyou1234",
            "exposphere2026", "Password@1234", "aaaaaaaaaaaa"})
    void commonOrRepeatedPasswordsFail(String password) {
        assertThat(policy.problem(password, "asha@example.com"))
                .contains("This password is too common or too simple. Choose another.");
    }

    @Test
    void passwordsContainingTheEmailNameFail() {
        assertThat(policy.problem("ashasecret-2026!", "asha@example.com"))
                .contains("Do not use your email address in the password.");
        assertThat(policy.problem("ASHA.RAO-secret-99", "asha.rao@example.com"))
                .contains("Do not use your email address in the password.");
        // very short names are not checked: too many false alarms
        assertThat(policy.problem("al-long-passphrase-1", "al@example.com")).isEmpty();
    }
}
