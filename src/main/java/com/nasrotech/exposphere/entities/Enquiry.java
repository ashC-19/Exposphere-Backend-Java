package com.nasrotech.exposphere.entities;

import com.nasrotech.exposphere.enums.EnquiryStatus;
import com.nasrotech.exposphere.enums.EnquiryType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/**
 * An enquiry sent from the public Contact form (sub-module 3.1). Personal data: never log these values,
 * only the reference. The database enforces the same limits (V2__create_enquiries.sql).
 */
@Getter
@Setter
@Entity
@Table(name = "enquiries")
public class Enquiry extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 15, updatable = false)
    private String reference;

    @Column(name = "idempotency_key", nullable = false, unique = true, updatable = false)
    private UUID idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "enquiry_type", nullable = false, length = 20)
    private EnquiryType enquiryType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EnquiryStatus status = EnquiryStatus.NEW;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(length = 30)
    private String phone;

    @Column(length = 150)
    private String organisation;

    @Column(name = "service_slug", length = 60)
    private String serviceSlug;

    @Column(name = "event_date")
    private LocalDate eventDate;

    @Column(name = "event_location", length = 150)
    private String eventLocation;

    @Column(name = "audience_size", length = 150)
    private String audienceSize;

    @Column(length = 150)
    private String budget;

    @Column(name = "proposal_deadline")
    private LocalDate proposalDeadline;

    @Column(name = "project_reference", length = 150)
    private String projectReference;

    @Column(name = "partnership_type", length = 150)
    private String partnershipType;

    /** Slug of the published case study the enquiry started from (5.6), or null. */
    @Column(name = "context_project", length = 120)
    private String contextProject;

    @Column(nullable = false, length = 2000)
    private String message;

    @Column(name = "consent_at", nullable = false, updatable = false)
    private Instant consentAt;

    @Column(name = "privacy_policy_version", nullable = false, length = 20, updatable = false)
    private String privacyPolicyVersion;

    @Column(name = "notified_at")
    private Instant notifiedAt;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    /** The staff member working on it (4.2); null when unassigned. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_to")
    private AdminUser assignedTo;

    /** Optional reason given when the enquiry is closed. */
    @Column(name = "closed_reason", length = 300)
    private String closedReason;

    @Version
    private long version;
}
