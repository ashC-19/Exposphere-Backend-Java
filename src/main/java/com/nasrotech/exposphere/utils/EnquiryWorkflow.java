package com.nasrotech.exposphere.utils;

import com.nasrotech.exposphere.enums.EnquiryStatus;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The approved enquiry workflow (Q-4.2-1): New → In progress → Contacted → Closed; Spam from any other status (Closed included);
 * Closed and Spam can be reopened to In progress. The admin app shows only these moves; the API enforces them.
 */
public final class EnquiryWorkflow {

    private static final Map<EnquiryStatus, List<EnquiryStatus>> NEXT = new EnumMap<>(EnquiryStatus.class);
    private static final Map<EnquiryStatus, String> LABELS = new EnumMap<>(EnquiryStatus.class);

    static {
        NEXT.put(EnquiryStatus.NEW, List.of(EnquiryStatus.IN_PROGRESS, EnquiryStatus.SPAM));
        NEXT.put(EnquiryStatus.IN_PROGRESS, List.of(EnquiryStatus.CONTACTED, EnquiryStatus.SPAM));
        NEXT.put(EnquiryStatus.CONTACTED, List.of(EnquiryStatus.CLOSED, EnquiryStatus.SPAM));
        NEXT.put(EnquiryStatus.CLOSED, List.of(EnquiryStatus.IN_PROGRESS, EnquiryStatus.SPAM));
        NEXT.put(EnquiryStatus.SPAM, List.of(EnquiryStatus.IN_PROGRESS));
        LABELS.put(EnquiryStatus.NEW, "New");
        LABELS.put(EnquiryStatus.IN_PROGRESS, "In progress");
        LABELS.put(EnquiryStatus.CONTACTED, "Contacted");
        LABELS.put(EnquiryStatus.CLOSED, "Closed");
        LABELS.put(EnquiryStatus.SPAM, "Spam");
    }

    private EnquiryWorkflow() {}

    public static List<EnquiryStatus> next(EnquiryStatus from) {
        return NEXT.get(from);
    }

    public static boolean allowed(EnquiryStatus from, EnquiryStatus to) {
        return NEXT.get(from).contains(to);
    }

    public static String label(EnquiryStatus status) {
        return LABELS.get(status);
    }
}
