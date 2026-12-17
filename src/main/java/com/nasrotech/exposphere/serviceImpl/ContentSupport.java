package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.entities.MediaAsset;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.enums.ContentAction;
import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.exceptions.BusinessException;
import com.nasrotech.exposphere.exceptions.ConflictException;
import com.nasrotech.exposphere.models.ContentModels.AssetRef;
import com.nasrotech.exposphere.models.ContentModels.Permission;
import com.nasrotech.exposphere.models.ContentModels.PermissionInput;
import com.nasrotech.exposphere.models.ContentModels.Problem;
import com.nasrotech.exposphere.models.ContentModels.PublicImage;
import com.nasrotech.exposphere.security.AdminPrincipal;
import com.nasrotech.exposphere.utils.EnquiryValidator;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Checks and conversions shared by projects and gallery items (5.2). */
final class ContentSupport {

    static final List<String> CATEGORIES = EnquiryValidator.SERVICE_SLUGS;
    static final List<String> PERMISSION_METHODS = List.of("EMAIL", "WRITTEN", "VERBAL");

    private ContentSupport() {}

    static AdminPrincipal actor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AdminPrincipal principal) {
            return principal;
        }
        throw new IllegalStateException("No signed-in staff member");
    }

    static boolean isAdmin() {
        return actor().role() == AdminRole.ADMIN;
    }

    static void requireAdmin() {
        if (!isAdmin()) {
            throw new AccessDeniedException("ADMIN only");
        }
    }

    static ContentAction parseAction(String value) {
        try {
            return ContentAction.valueOf(value == null ? "" : value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Unknown action.");
        }
    }

    static void checkVersion(Long expected, long actual, String what) {
        if (expected == null || expected != actual) {
            throw new ConflictException(ErrorCode.CONCURRENT_CHANGE,
                    "Someone else changed this " + what + ". Reload it to see the latest version.");
        }
    }

    /** Trimmed text or null; records an error when required and empty, or too long. */
    static String text(String value, String field, int max, boolean required, Map<String, String> errors) {
        String trimmed = value == null ? null : value.strip();
        if (trimmed == null || trimmed.isEmpty()) {
            if (required) {
                errors.putIfAbsent(field, "This field is required.");
            }
            return null;
        }
        if (trimmed.length() > max) {
            errors.putIfAbsent(field, "Use " + String.format("%,d", max) + " characters or fewer.");
        }
        return trimmed;
    }

    static LocalDate date(String value, String field, Map<String, String> errors) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            errors.putIfAbsent(field, "Enter a date as YYYY-MM-DD.");
            return null;
        }
    }

    static String category(String value, String field, boolean required, Map<String, String> errors) {
        String trimmed = value == null ? null : value.strip();
        if (trimmed == null || trimmed.isEmpty()) {
            if (required) {
                errors.putIfAbsent(field, "Choose a category.");
            }
            return null;
        }
        if (!CATEGORIES.contains(trimmed)) {
            errors.putIfAbsent(field, "Choose one of the services as the category.");
        }
        return trimmed;
    }

    /** Validated permission record; parts may be missing (publish rules check completeness). */
    static Permission permission(PermissionInput in, Map<String, String> errors) {
        if (in == null) {
            return new Permission(null, null, null, null, null);
        }
        String givenBy = text(in.givenBy(), "permission", 150, false, errors);
        LocalDate date = date(in.date(), "permission", errors);
        String method = in.method() == null || in.method().isBlank() ? null : in.method().strip().toUpperCase(Locale.ROOT);
        if (method != null && !PERMISSION_METHODS.contains(method)) {
            errors.putIfAbsent("permission", "Choose email, written or verbal.");
        }
        String note = text(in.note(), "permission", 500, false, errors);
        String documentRef = text(in.documentRef(), "permission", 200, false, errors);
        return new Permission(givenBy, date, method, note, documentRef);
    }

    static boolean complete(Permission p) {
        return p.givenBy() != null && p.date() != null && p.method() != null;
    }

    static void permissionProblem(Permission p, List<Problem> problems) {
        if (!complete(p)) {
            problems.add(new Problem("permission",
                    "Record the client's permission: who gave it, the date and how (email, written or verbal)."));
        }
    }

    /** The publish rules for one image (X5-1, Q-5.2-2). Null when the image may be published. */
    static String imageProblem(MediaAsset asset) {
        if (asset.getAltText() == null || asset.getAltText().isBlank()) {
            return "Add alt text to every image in the media library.";
        }
        if (asset.isStock()) {
            return "Stock photos cannot be shown as ExpoSphere work.";
        }
        return null;
    }

    static String placeholderMessage() {
        return "This is placeholder content and cannot be published on this system.";
    }

    static AssetRef ref(MediaAsset a) {
        return a == null ? null
                : new AssetRef(a.getId(), "/media/" + a.getFileKey(), a.getWidth(), a.getHeight(), a.getAltText(),
                        a.isStock());
    }

    static PublicImage image(MediaAsset a, String caption, String query) {
        return new PublicImage("/media/" + a.getFileKey() + (query == null ? "" : query), a.getWidth(), a.getHeight(),
                a.getAltText(), caption);
    }
}
