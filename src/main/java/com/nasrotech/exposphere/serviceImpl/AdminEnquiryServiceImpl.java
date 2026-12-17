package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.entities.EnquiryHistoryEntry;
import com.nasrotech.exposphere.entities.EnquiryNote;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.enums.EnquiryStatus;
import com.nasrotech.exposphere.enums.EnquiryType;
import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.exceptions.BusinessException;
import com.nasrotech.exposphere.exceptions.ConflictException;
import com.nasrotech.exposphere.exceptions.FieldValidationException;
import com.nasrotech.exposphere.exceptions.ResourceNotFoundException;
import com.nasrotech.exposphere.models.AdminEnquiryDetail;
import com.nasrotech.exposphere.models.AdminEnquirySummary;
import com.nasrotech.exposphere.models.AssigneeRef;
import com.nasrotech.exposphere.models.AssigneeRequest;
import com.nasrotech.exposphere.models.NoteRequest;
import com.nasrotech.exposphere.models.StatusChangeRequest;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.repositories.EnquiryHistoryRepository;
import com.nasrotech.exposphere.repositories.EnquiryNoteRepository;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.security.AdminPrincipal;
import com.nasrotech.exposphere.service.AdminEnquiryService;
import com.nasrotech.exposphere.service.AuditService;
import com.nasrotech.exposphere.service.EnquiryNotificationService;
import com.nasrotech.exposphere.service.EnquiryNotificationService.Delivery;
import com.nasrotech.exposphere.specifications.EnquirySpecifications;
import com.nasrotech.exposphere.utils.EnquiryWorkflow;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin enquiry operations (4.2). Every change checks the version the user saw (no silent overwrite), writes the
 * enquiry history where relevant and the audit log, and never logs or audits enquiry content (names, messages, notes).
 */
@Service
@RequiredArgsConstructor
public class AdminEnquiryServiceImpl implements AdminEnquiryService {

    private static final Logger log = LoggerFactory.getLogger(AdminEnquiryServiceImpl.class);
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final String TARGET = "ENQUIRY";
    static final int DEFAULT_SIZE = 25;
    static final int MAX_SIZE = 100;
    static final int MAX_NOTE = 2000;
    static final int MAX_REASON = 300;
    static final int MAX_SEARCH = 100;

    private final EnquiryRepository enquiries;
    private final EnquiryHistoryRepository history;
    private final EnquiryNoteRepository notes;
    private final AdminUserRepository users;
    private final AuditService audit;
    private final EnquiryNotificationService notifications;
    private final Clock clock;
    private final JdbcTemplate jdbc;

    @Override
    @Transactional(readOnly = true)
    public Page<AdminEnquirySummary> list(Map<String, String> filters) {
        Map<String, String> errors = new LinkedHashMap<>();
        Specification<Enquiry> spec = (root, query, cb) -> cb.conjunction();

        String q = trimmed(filters.get("q"));
        if (q != null) {
            if (q.length() > MAX_SEARCH) {
                errors.put("q", "Use at most " + MAX_SEARCH + " characters.");
            } else {
                spec = spec.and(EnquirySpecifications.search(q));
            }
        }
        String status = trimmed(filters.get("status"));
        if (status != null) {
            try {
                spec = spec.and(EnquirySpecifications.status(EnquiryStatus.valueOf(status)));
            } catch (IllegalArgumentException e) {
                errors.put("status", "Unknown status.");
            }
        }
        String type = trimmed(filters.get("type"));
        if (type != null) {
            try {
                spec = spec.and(EnquirySpecifications.type(EnquiryType.valueOf(type)));
            } catch (IllegalArgumentException e) {
                errors.put("type", "Unknown enquiry type.");
            }
        }
        String service = trimmed(filters.get("service"));
        if (service != null) {
            spec = spec.and(EnquirySpecifications.service(service));
        }
        String assignee = trimmed(filters.get("assignee"));
        if (assignee != null) {
            if ("none".equals(assignee)) {
                spec = spec.and(EnquirySpecifications.unassigned());
            } else {
                try {
                    spec = spec.and(EnquirySpecifications.assignedTo(Long.valueOf(assignee)));
                } catch (NumberFormatException e) {
                    errors.put("assignee", "Unknown user.");
                }
            }
        }
        LocalDate from = date(filters.get("from"), "from", errors);
        LocalDate to = date(filters.get("to"), "to", errors);
        if (from != null) {
            spec = spec.and(EnquirySpecifications.receivedFrom(from.atStartOfDay(INDIA).toInstant()));
        }
        if (to != null) {
            spec = spec.and(EnquirySpecifications.receivedBefore(to.plusDays(1).atStartOfDay(INDIA).toInstant()));
        }
        if (from != null && to != null && to.isBefore(from)) {
            errors.put("to", "The end date is before the start date.");
        }
        String since = trimmed(filters.get("since"));
        if (since != null) {
            try {
                // Exact moment ("new since your last visit"): strictly after it.
                Instant moment = Instant.parse(since);
                spec = spec.and((root, query, cb) -> cb.greaterThan(root.get("createdOn"), moment));
            } catch (DateTimeParseException e) {
                errors.put("since", "Use a moment like 2026-12-31T10:00:00Z.");
            }
        }
        String sort = trimmed(filters.get("sort"));
        Sort.Direction direction = Sort.Direction.DESC;
        if (sort != null && !"newest".equals(sort)) {
            if ("oldest".equals(sort)) {
                direction = Sort.Direction.ASC;
            } else {
                errors.put("sort", "Sort by newest or oldest.");
            }
        }
        int page = number(filters.get("page"), "page", 0, 0, 100_000, errors);
        int size = number(filters.get("size"), "size", DEFAULT_SIZE, 1, MAX_SIZE, errors);
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
        PageRequest request = PageRequest.of(page, size, Sort.by(direction, "createdOn").and(Sort.by(direction, "id")));
        return enquiries.findAll(spec, request).map(AdminEnquiryServiceImpl::summary);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminEnquiryDetail detail(String reference) {
        return detail(find(reference));
    }

    @Override
    @Transactional
    public AdminEnquiryDetail changeStatus(String reference, StatusChangeRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        EnquiryStatus target = null;
        if (request == null || request.status() == null) {
            errors.put("status", "Choose a status.");
        } else {
            try {
                target = EnquiryStatus.valueOf(request.status());
            } catch (IllegalArgumentException e) {
                errors.put("status", "Unknown status.");
            }
        }
        String reason = request == null ? null : trimmed(request.reason());
        if (reason != null && reason.length() > MAX_REASON) {
            errors.put("reason", "Use at most " + MAX_REASON + " characters.");
        }
        requireVersion(request == null ? null : request.version(), errors);
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
        Enquiry enquiry = find(reference);
        checkVersion(enquiry, request.version());
        EnquiryStatus from = enquiry.getStatus();
        if (!EnquiryWorkflow.allowed(from, target)) {
            String allowed = EnquiryWorkflow.next(from).stream().map(EnquiryWorkflow::label)
                    .collect(Collectors.joining(", "));
            throw new BusinessException(ErrorCode.BUSINESS_RULE, "An enquiry cannot move from "
                    + EnquiryWorkflow.label(from) + " to " + EnquiryWorkflow.label(target) + ". Allowed: " + allowed
                    + ".");
        }
        enquiry.setStatus(target);
        enquiry.setClosedReason(target == EnquiryStatus.CLOSED ? reason : null);
        touch(enquiry);
        addHistory(enquiry, EnquiryHistoryEntry.STATUS, from.name(), target.name(),
                target == EnquiryStatus.CLOSED ? reason : null);
        audit.record(AuditAction.ENQUIRY_STATUS_CHANGED, TARGET, reference, from.name() + " -> " + target.name());
        log.info("Enquiry {} status {} -> {}", reference, from, target);
        return detail(enquiry);
    }

    @Override
    @Transactional
    public AdminEnquiryDetail assign(String reference, AssigneeRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        requireVersion(request == null ? null : request.version(), errors);
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
        AdminUser assignee = null;
        if (request.userId() != null) {
            assignee = users.findById(request.userId()).filter(AdminUser::isEnabled)
                    .orElseThrow(() -> FieldValidationException.of("userId", "Choose an active user."));
        }
        Enquiry enquiry = find(reference);
        checkVersion(enquiry, request.version());
        AdminUser previous = enquiry.getAssignedTo();
        enquiry.setAssignedTo(assignee);
        touch(enquiry);
        addHistory(enquiry, EnquiryHistoryEntry.ASSIGNMENT, previous == null ? null : previous.getDisplayName(),
                assignee == null ? null : assignee.getDisplayName(), null);
        audit.record(AuditAction.ENQUIRY_ASSIGNED, TARGET, reference,
                assignee == null ? "unassigned" : "user " + assignee.getId());
        return detail(enquiry);
    }

    @Override
    @Transactional
    public AdminEnquiryDetail addNote(String reference, NoteRequest request) {
        String body = request == null || request.body() == null ? "" : request.body().strip();
        if (body.isEmpty()) {
            throw FieldValidationException.of("body", "Write a note.");
        }
        if (body.length() > MAX_NOTE) {
            throw FieldValidationException.of("body", "Use at most " + MAX_NOTE + " characters.");
        }
        Enquiry enquiry = find(reference);
        AdminPrincipal actor = actor();
        EnquiryNote note = new EnquiryNote();
        note.setEnquiryId(enquiry.getId());
        note.setAuthorUserId(actor.id());
        note.setAuthorLabel(actor.displayName());
        note.setBody(body);
        note.setCreatedOn(clock.instant());
        notes.saveAndFlush(note);
        audit.record(AuditAction.ENQUIRY_NOTE_ADDED, TARGET, reference, null);
        return detail(enquiry);
    }

    @Override
    @Transactional
    public Delivery resendAcknowledgement(String reference) {
        Enquiry enquiry = find(reference);
        Delivery delivery = notifications.resendAcknowledgement(enquiry);
        audit.record(AuditAction.ENQUIRY_ACKNOWLEDGEMENT_RESENT, TARGET, reference, delivery.name());
        return delivery;
    }

    @Override
    @Transactional
    public void delete(String reference, String confirmation) {
        Enquiry enquiry = find(reference);
        if (confirmation == null || !confirmation.strip().equalsIgnoreCase(enquiry.getReference())) {
            throw FieldValidationException.of("confirm", "Type the enquiry reference to confirm deletion.");
        }
        enquiries.delete(enquiry);
        enquiries.flush();
        audit.record(AuditAction.ENQUIRY_DELETED, TARGET, enquiry.getReference(), null);
        log.info("Enquiry {} deleted", enquiry.getReference());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssigneeRef> assignees() {
        return users.findByEnabledTrueOrderByDisplayNameAscIdAsc().stream()
                .map(u -> new AssigneeRef(u.getId(), u.getDisplayName())).toList();
    }

    // --- helpers ---

    private Enquiry find(String reference) {
        String ref = reference == null ? "" : reference.strip().toUpperCase(Locale.ROOT);
        return enquiries.findByReference(ref)
                .orElseThrow(() -> new ResourceNotFoundException("Enquiry not found"));
    }

    private static void requireVersion(Long version, Map<String, String> errors) {
        if (version == null) {
            errors.put("version", "Reload the enquiry and try again.");
        }
    }

    private static void checkVersion(Enquiry enquiry, long seen) {
        if (enquiry.getVersion() != seen) {
            throw new ConflictException(ErrorCode.CONCURRENT_CHANGE,
                    "Someone else changed this enquiry. Reload it and try again.");
        }
    }

    private void touch(Enquiry enquiry) {
        enquiry.setModifiedBy(actor().email());
        enquiries.saveAndFlush(enquiry); // flush now: the response carries the new version
    }

    private void addHistory(Enquiry enquiry, String kind, String from, String to, String note) {
        AdminPrincipal actor = actor();
        EnquiryHistoryEntry entry = new EnquiryHistoryEntry();
        entry.setEnquiryId(enquiry.getId());
        entry.setOccurredAt(clock.instant());
        entry.setActorUserId(actor.id());
        entry.setActorLabel(actor.displayName());
        entry.setKind(kind);
        entry.setFromValue(from);
        entry.setToValue(to);
        entry.setNote(note);
        history.saveAndFlush(entry);
    }

    private static AdminPrincipal actor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AdminPrincipal principal) {
            return principal;
        }
        throw new IllegalStateException("No signed-in staff member");
    }

    private AdminEnquiryDetail detail(Enquiry e) {
        List<AdminEnquiryDetail.History> events = history.findByEnquiryIdOrderByOccurredAtDescIdDesc(e.getId())
                .stream().map(h -> new AdminEnquiryDetail.History(h.getOccurredAt(), h.getActorLabel(), h.getKind(),
                        h.getFromValue(), h.getToValue(), h.getNote()))
                .toList();
        List<AdminEnquiryDetail.Note> noteList = notes.findByEnquiryIdOrderByCreatedOnDescIdDesc(e.getId()).stream()
                .map(n -> new AdminEnquiryDetail.Note(n.getId(), n.getCreatedOn(), n.getAuthorLabel(), n.getBody()))
                .toList();
        return new AdminEnquiryDetail(e.getReference(), e.getCreatedOn(), e.getStatus(), e.getVersion(),
                EnquiryWorkflow.next(e.getStatus()), e.getClosedReason(), assignee(e.getAssignedTo()),
                e.getEnquiryType(), e.getFullName(), e.getEmail(), e.getPhone(), e.getOrganisation(),
                e.getServiceSlug(), e.getEventDate(), e.getEventLocation(), e.getAudienceSize(), e.getBudget(),
                e.getProposalDeadline(), e.getProjectReference(), e.getPartnershipType(), contextProject(e), e.getMessage(),
                e.getConsentAt(), e.getPrivacyPolicyVersion(), e.getNotifiedAt(), e.getAcknowledgedAt(), events,
                noteList);
    }

    private AdminEnquiryDetail.ContextProject contextProject(Enquiry e) {
        if (e.getContextProject() == null) {
            return null;
        }
        List<String> titles = jdbc.queryForList("SELECT title FROM projects WHERE slug = ?", String.class,
                e.getContextProject());
        return new AdminEnquiryDetail.ContextProject(e.getContextProject(), titles.isEmpty() ? null : titles.get(0));
    }

    private static AdminEnquirySummary summary(Enquiry e) {
        return new AdminEnquirySummary(e.getReference(), e.getCreatedOn(), e.getFullName(), e.getOrganisation(),
                e.getEnquiryType(), e.getServiceSlug(), e.getStatus(), assignee(e.getAssignedTo()));
    }

    private static AssigneeRef assignee(AdminUser user) {
        return user == null ? null : new AssigneeRef(user.getId(), user.getDisplayName());
    }

    private static String trimmed(String value) {
        if (value == null) {
            return null;
        }
        String t = value.strip();
        return t.isEmpty() ? null : t;
    }

    private static LocalDate date(String value, String field, Map<String, String> errors) {
        String t = trimmed(value);
        if (t == null) {
            return null;
        }
        try {
            return LocalDate.parse(t);
        } catch (DateTimeParseException e) {
            errors.put(field, "Use a date like 2026-12-31.");
            return null;
        }
    }

    private static int number(String value, String field, int fallback, int min, int max, Map<String, String> errors) {
        String t = trimmed(value);
        if (t == null) {
            return fallback;
        }
        try {
            int n = Integer.parseInt(t);
            if (n >= min && n <= max) {
                return n;
            }
        } catch (NumberFormatException e) {
            // reported below
        }
        errors.put(field, "Use a whole number from " + min + " to " + max + ".");
        return fallback;
    }
}
