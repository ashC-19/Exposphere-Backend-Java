package com.nasrotech.exposphere.entities;

import com.nasrotech.exposphere.enums.AuditAction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** One audit log entry (X4-3): who, what, when and which record. Written once, never changed. */
@Getter
@Setter
@Entity
@Table(name = "audit_log")
public class AuditLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    /** The staff member, or null for system actions and sign-in attempts on unknown accounts. */
    @Column(name = "actor_user_id", updatable = false)
    private Long actorUserId;

    /** The actor's email at the time, or "system:…" / "unknown". */
    @Column(name = "actor_label", nullable = false, length = 254, updatable = false)
    private String actorLabel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40, updatable = false)
    private AuditAction action;

    @Column(name = "target_type", length = 30, updatable = false)
    private String targetType;

    @Column(name = "target_ref", length = 80, updatable = false)
    private String targetRef;

    @Column(length = 500, updatable = false)
    private String detail;

    @Column(name = "correlation_id", length = 64, updatable = false)
    private String correlationId;
}
