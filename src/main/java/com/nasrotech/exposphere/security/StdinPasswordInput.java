package com.nasrotech.exposphere.security;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Reads one line from standard input (--password-stdin), for scripted test accounts. Nothing is echoed. */
public class StdinPasswordInput implements PasswordInput {

    private final InputStream in;

    public StdinPasswordInput(InputStream in) {
        this.in = in;
    }

    @Override
    public char[] read(String prompt) {
        try {
            String line = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).readLine();
            return line == null ? null : line.toCharArray();
        } catch (IOException e) {
            return null;
        }
    }
}
