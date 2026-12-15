package com.nasrotech.exposphere.models;

import java.util.List;

/**
 * One composed email (3.4). {@code kind} is "notification" or "acknowledgement"; {@code reference} is the only value
 * that may be logged about it.
 */
public record EmailMessage(String kind, String reference, List<String> to, String replyTo, String subject,
        String text, String html) {
}
