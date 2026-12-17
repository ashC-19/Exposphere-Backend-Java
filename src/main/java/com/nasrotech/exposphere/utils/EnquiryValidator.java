package com.nasrotech.exposphere.utils;

import com.nasrotech.exposphere.enums.EnquiryType;
import com.nasrotech.exposphere.exceptions.EnquiryValidationException;
import com.nasrotech.exposphere.models.EnquiryRequest;
import com.nasrotech.exposphere.models.ValidatedEnquiry;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Server-side enquiry validation. Mirrors exposphere-web/src/lib/enquiry/validation.ts exactly (same limits, same
 * messages); the shared file validation-cases.json is run on both sides (R-7). Two deliberate differences: dates
 * are checked against today in India with one day of tolerance (R-4), and impossible dates are refused.
 */
@Component
public class EnquiryValidator {

    /** The form's messages, keyed as in validation-cases.json. */
    public static final Map<String, String> MESSAGES = Map.of(
            "fullName", "Enter your full name",
            "email", "Enter a valid email address, like name@company.com",
            "phone", "Enter a valid phone number, or leave it blank",
            "organisationRequired", "Enter your organisation's name",
            "messageShort", "Tell us a little about your enquiry (at least 10 characters)",
            "messageLong", "Keep your message under 2,000 characters",
            "pastDate", "Choose a date from today onwards",
            "tooLong", "Keep this under 150 characters",
            "consent", "Please agree to the Privacy Policy to send your enquiry");

    static final String TYPE_MESSAGE = "Choose what your enquiry is about";
    static final String KEY_MESSAGE = "This form could not be sent. Please reload the page and try again.";
    static final String CONSENT_MESSAGE = MESSAGES.get("consent");

    /** The 8 services of the website, in the site's order. */
    public static final List<String> SERVICE_SLUGS = List.of(
            "exhibitions-trade-shows", "corporate-events", "luxury-weddings", "concerts-entertainment",
            "brand-activations", "festival-cultural-events", "fashion-shows", "sports-events");

    private static final Map<String, EnquiryType> TYPES = Map.of(
            "event", EnquiryType.EVENT,
            "proposal", EnquiryType.PROPOSAL,
            "existing-project", EnquiryType.EXISTING_PROJECT,
            "partnership", EnquiryType.PARTNERSHIP,
            "general", EnquiryType.GENERAL);

    private static final Map<EnquiryType, Set<String>> TYPE_FIELDS = Map.of(
            EnquiryType.EVENT, Set.of("service", "eventDate", "eventLocation", "audienceSize", "budget"),
            EnquiryType.PROPOSAL, Set.of("service", "budget", "proposalDeadline"),
            EnquiryType.EXISTING_PROJECT, Set.of("projectReference"),
            EnquiryType.PARTNERSHIP, Set.of("partnershipType"),
            EnquiryType.GENERAL, Set.of());

    // Same patterns as the web; Unicode-aware \s like JavaScript.
    private static final Pattern EMAIL =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern PHONE_CHARS = Pattern.compile("^[0-9 +\\-()]+$");
    private static final Pattern DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    /** Same rule as project slugs (Flyway V5 / V7). */
    private static final Pattern SLUG = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final int SLUG_MAX = 120;
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final int SHORT_TEXT = 150;

    private final Clock clock;

    public EnquiryValidator(Clock clock) {
        this.clock = clock;
    }

    /** Returns the cleaned enquiry, or throws EnquiryValidationException with every field error. */
    public ValidatedEnquiry validate(EnquiryRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        ValidatedEnquiry result = new ValidatedEnquiry();

        String typeValue = clean(request.getEnquiryType());
        EnquiryType type = typeValue == null ? null : TYPES.get(typeValue);
        if (type == null) {
            errors.put("enquiryType", TYPE_MESSAGE);
        }
        result.setEnquiryType(type);

        String fullName = text(request.getFullName());
        if (fullName.length() < 2 || fullName.length() > 100) {
            errors.put("fullName", MESSAGES.get("fullName"));
        }
        result.setFullName(fullName);

        String email = text(request.getEmail());
        if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
            errors.put("email", MESSAGES.get("email"));
        }
        result.setEmail(email);

        String phone = clean(request.getPhone());
        if (phone != null) {
            long digits = phone.chars().filter(Character::isDigit).count();
            if (!PHONE_CHARS.matcher(phone).matches() || digits < 7 || digits > 15) {
                errors.put("phone", MESSAGES.get("phone"));
            }
        }
        result.setPhone(phone);

        String organisation = clean(request.getOrganisation());
        if (type == EnquiryType.PARTNERSHIP && organisation == null) {
            errors.put("organisation", MESSAGES.get("organisationRequired"));
        } else if (organisation != null && organisation.length() > SHORT_TEXT) {
            errors.put("organisation", MESSAGES.get("tooLong"));
        }
        result.setOrganisation(organisation);

        if (type != null) {
            Set<String> fields = TYPE_FIELDS.get(type);
            if (fields.contains("service")) {
                String service = clean(request.getService());
                result.setServiceSlug(service != null && SERVICE_SLUGS.contains(service) ? service : null);
            }
            if (fields.contains("eventDate")) {
                result.setEventDate(date("eventDate", request.getEventDate(), errors));
            }
            if (fields.contains("proposalDeadline")) {
                result.setProposalDeadline(date("proposalDeadline", request.getProposalDeadline(), errors));
            }
            if (fields.contains("eventLocation")) {
                result.setEventLocation(shortText("eventLocation", request.getEventLocation(), errors));
            }
            if (fields.contains("audienceSize")) {
                result.setAudienceSize(shortText("audienceSize", request.getAudienceSize(), errors));
            }
            if (fields.contains("budget")) {
                result.setBudget(shortText("budget", request.getBudget(), errors));
            }
            if (fields.contains("projectReference")) {
                result.setProjectReference(shortText("projectReference", request.getProjectReference(), errors));
            }
            if (fields.contains("partnershipType")) {
                result.setPartnershipType(shortText("partnershipType", request.getPartnershipType(), errors));
            }
        }

        String project = clean(request.getContextProject());
        result.setContextProject(project != null && project.length() <= SLUG_MAX && SLUG.matcher(project).matches()
                ? project : null);

        String message = text(request.getMessage());
        if (message.length() < 10) {
            errors.put("message", MESSAGES.get("messageShort"));
        } else if (message.length() > 2000) {
            errors.put("message", MESSAGES.get("messageLong"));
        }
        result.setMessage(message);

        result.setIdempotencyKey(uuid(request.getIdempotencyKey()));
        if (result.getIdempotencyKey() == null) {
            errors.put("idempotencyKey", KEY_MESSAGE);
        }
        if (!Boolean.TRUE.equals(request.getConsent())) {
            errors.put("consent", CONSENT_MESSAGE);
        }

        if (!errors.isEmpty()) {
            throw new EnquiryValidationException(errors);
        }
        return result;
    }

    private String shortText(String field, String value, Map<String, String> errors) {
        String v = clean(value);
        if (v != null && v.length() > SHORT_TEXT) {
            errors.put(field, MESSAGES.get("tooLong"));
        }
        return v;
    }

    private LocalDate date(String field, String value, Map<String, String> errors) {
        String v = clean(value);
        if (v == null) {
            return null;
        }
        // Visitors in other time zones may still be on "yesterday" in India's terms: one day of tolerance (R-4).
        LocalDate earliest = LocalDate.now(clock.withZone(INDIA)).minusDays(1);
        try {
            LocalDate date = DATE.matcher(v).matches() ? LocalDate.parse(v) : null;
            if (date != null && !date.isBefore(earliest)) {
                return date;
            }
        } catch (DateTimeParseException impossibleDate) {
            // reported below
        }
        errors.put(field, MESSAGES.get("pastDate"));
        return null;
    }

    private static UUID uuid(String value) {
        String v = clean(value);
        if (v == null || v.length() != 36) {
            return null;
        }
        try {
            return UUID.fromString(v);
        } catch (IllegalArgumentException notAUuid) {
            return null;
        }
    }

    /** Trimmed like JavaScript's trim() (also no-break space and BOM); never null. */
    static String text(String value) {
        if (value == null) {
            return "";
        }
        int start = 0;
        int end = value.length();
        while (start < end && isJsWhitespace(value.charAt(start))) {
            start++;
        }
        while (end > start && isJsWhitespace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }

    private static boolean isJsWhitespace(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\uFEFF';
    }

    /** Trimmed text, or null when empty. */
    private static String clean(String value) {
        String v = text(value);
        return v.isEmpty() ? null : v;
    }
}
