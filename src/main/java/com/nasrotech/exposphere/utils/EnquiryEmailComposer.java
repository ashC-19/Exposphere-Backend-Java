package com.nasrotech.exposphere.utils;

import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.enums.EnquiryType;
import com.nasrotech.exposphere.models.EmailMessage;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

/**
 * Builds the two enquiry emails from the Thymeleaf templates in templates/email (3.4). Visitor text is always output
 * escaped in HTML. The acknowledgement repeats nothing the visitor typed (R-6): only the reference and our contact
 * details. Wording is draft, for owner review.
 */
public class EnquiryEmailComposer {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm 'IST'", Locale.ENGLISH).withZone(INDIA);

    /** Same labels as exposphere-web src/content/enquiry.ts. */
    private static final Map<EnquiryType, String> TYPE_LABELS = Map.of(
            EnquiryType.EVENT, "Event enquiry",
            EnquiryType.PROPOSAL, "Proposal request",
            EnquiryType.EXISTING_PROJECT, "Existing project / client enquiry",
            EnquiryType.PARTNERSHIP, "Partnership / collaboration",
            EnquiryType.GENERAL, "General enquiry");

    /** Same names as exposphere-web src/content/services.ts. */
    private static final Map<String, String> SERVICE_NAMES = Map.of(
            "exhibitions-trade-shows", "Exhibitions & Trade Shows",
            "corporate-events", "Corporate Events",
            "luxury-weddings", "Luxury Weddings",
            "concerts-entertainment", "Concerts & Entertainment",
            "brand-activations", "Brand Activations",
            "festival-cultural-events", "Festival & Cultural Events",
            "fashion-shows", "Fashion Shows",
            "sports-events", "Sports Events");

    /** Approved contact details (PROGRESS.md, same as exposphere-web src/content/site.ts). */
    static final String CONTACT_EMAIL = "info@exposphere.in";
    static final String CONTACT_PHONE = "+91 75063 83386";
    static final String CONTACT_ADDRESS = "Shivlane, Versova, Andheri West, Mumbai-400061";

    private final ITemplateEngine templates;

    public EnquiryEmailComposer(ITemplateEngine templates) {
        this.templates = templates;
    }

    /** One label/value line of the notification. */
    @Getter
    @AllArgsConstructor
    public static class Row {
        private final String label;
        private final String value;
    }

    public EmailMessage notification(Enquiry e, List<String> recipients) {
        String type = TYPE_LABELS.get(e.getEnquiryType());
        List<Row> rows = new ArrayList<>();
        add(rows, "Reference", e.getReference());
        add(rows, "Received", time(e.getCreatedOn()));
        add(rows, "Enquiry type", type);
        add(rows, "Full name", e.getFullName());
        add(rows, "Email", e.getEmail());
        add(rows, "Phone", e.getPhone());
        add(rows, "Organisation", e.getOrganisation());
        add(rows, "Service", e.getServiceSlug() == null ? null : SERVICE_NAMES.getOrDefault(e.getServiceSlug(), e.getServiceSlug()));
        add(rows, "Event date (approximate)", date(e.getEventDate()));
        add(rows, "Event location / city", e.getEventLocation());
        add(rows, "Expected audience", e.getAudienceSize());
        add(rows, "Budget", e.getBudget());
        add(rows, "Proposal needed by", date(e.getProposalDeadline()));
        add(rows, "Project reference", e.getProjectReference());
        add(rows, "Partnership type", e.getPartnershipType());
        add(rows, "Privacy Policy", "Agreed " + time(e.getConsentAt()) + " (version " + e.getPrivacyPolicyVersion() + ")");

        Context context = new Context(Locale.ENGLISH);
        context.setVariable("reference", e.getReference());
        context.setVariable("type", type);
        context.setVariable("rows", rows);
        context.setVariable("message", e.getMessage());
        return new EmailMessage("notification", e.getReference(), List.copyOf(recipients), e.getEmail(),
                "New enquiry " + e.getReference() + ": " + type,
                templates.process("enquiry-notification.txt", context),
                templates.process("enquiry-notification.html", context));
    }

    public EmailMessage acknowledgement(Enquiry e) {
        Context context = new Context(Locale.ENGLISH);
        context.setVariable("reference", e.getReference());
        context.setVariable("contactEmail", CONTACT_EMAIL);
        context.setVariable("contactPhone", CONTACT_PHONE);
        context.setVariable("contactAddress", CONTACT_ADDRESS);
        return new EmailMessage("acknowledgement", e.getReference(), List.of(e.getEmail()), null,
                "We have received your enquiry (" + e.getReference() + ")",
                templates.process("enquiry-acknowledgement.txt", context),
                templates.process("enquiry-acknowledgement.html", context));
    }

    private static void add(List<Row> rows, String label, String value) {
        if (value != null && !value.isBlank()) {
            rows.add(new Row(label, value));
        }
    }

    private static String date(LocalDate date) {
        return date == null ? null : DATE.format(date);
    }

    private static String time(Instant instant) {
        return instant == null ? null : DATE_TIME.format(instant);
    }
}
