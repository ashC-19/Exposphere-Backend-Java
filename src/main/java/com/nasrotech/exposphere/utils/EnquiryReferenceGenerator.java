package com.nasrotech.exposphere.utils;

import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.random.RandomGenerator;

/**
 * Creates enquiry references such as {@code EXP-2612-7K3M9Q}: year and month in India time plus six random
 * characters. Look-alike characters (0, O, 1, I) are never used, so a reference is easy to read out on the phone.
 * The reference does not reveal how many enquiries exist. Uniqueness is checked by the caller.
 */
public class EnquiryReferenceGenerator {

    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int RANDOM_LENGTH = 6;
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter YEAR_MONTH = DateTimeFormatter.ofPattern("yyMM");

    private final Clock clock;
    private final RandomGenerator random;

    public EnquiryReferenceGenerator(Clock clock, RandomGenerator random) {
        this.clock = clock;
        this.random = random;
    }

    public String next() {
        StringBuilder reference = new StringBuilder("EXP-")
                .append(YEAR_MONTH.format(clock.instant().atZone(INDIA)))
                .append('-');
        for (int i = 0; i < RANDOM_LENGTH; i++) {
            reference.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return reference.toString();
    }
}
