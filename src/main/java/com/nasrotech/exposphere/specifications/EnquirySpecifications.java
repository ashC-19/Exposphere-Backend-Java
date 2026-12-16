package com.nasrotech.exposphere.specifications;

import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.enums.EnquiryStatus;
import com.nasrotech.exposphere.enums.EnquiryType;
import java.time.Instant;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/** Filters for the admin enquiry list (4.2). Search is case-insensitive and treats % and _ as plain characters. */
public final class EnquirySpecifications {

    private EnquirySpecifications() {}

    /** Reference, name, email or organisation contains the text. */
    public static Specification<Enquiry> search(String text) {
        String pattern = "%" + text.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%")
                .replace("_", "\\_") + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("reference")), pattern, '\\'),
                cb.like(cb.lower(root.get("fullName")), pattern, '\\'),
                cb.like(cb.lower(root.get("email")), pattern, '\\'),
                cb.like(cb.lower(root.get("organisation")), pattern, '\\'));
    }

    public static Specification<Enquiry> status(EnquiryStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Enquiry> type(EnquiryType type) {
        return (root, query, cb) -> cb.equal(root.get("enquiryType"), type);
    }

    public static Specification<Enquiry> service(String slug) {
        return (root, query, cb) -> cb.equal(root.get("serviceSlug"), slug);
    }

    public static Specification<Enquiry> assignedTo(Long userId) {
        return (root, query, cb) -> cb.equal(root.get("assignedTo").get("id"), userId);
    }

    public static Specification<Enquiry> unassigned() {
        return (root, query, cb) -> cb.isNull(root.get("assignedTo"));
    }

    public static Specification<Enquiry> receivedFrom(Instant from) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdOn"), from);
    }

    public static Specification<Enquiry> receivedBefore(Instant before) {
        return (root, query, cb) -> cb.lessThan(root.get("createdOn"), before);
    }
}
