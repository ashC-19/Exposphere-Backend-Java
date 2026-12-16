package com.nasrotech.exposphere.security;

import java.io.Console;
import java.util.Arrays;

/** Reads the password twice from the terminal without showing it. Null when there is no terminal. */
public class ConsolePasswordInput implements PasswordInput {

    private final Console console;

    public ConsolePasswordInput(Console console) {
        this.console = console;
    }

    @Override
    public char[] read(String prompt) {
        if (console == null) {
            return null;
        }
        char[] first = console.readPassword(prompt);
        char[] second = console.readPassword("Type it again: ");
        if (first == null || second == null) {
            return null;
        }
        boolean same = Arrays.equals(first, second);
        Arrays.fill(second, '\0');
        if (!same) {
            Arrays.fill(first, '\0');
            throw new IllegalStateException("The two passwords do not match.");
        }
        return first;
    }
}
