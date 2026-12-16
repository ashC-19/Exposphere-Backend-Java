package com.nasrotech.exposphere.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** One status change or assignment of an enquiry (4.2, Q-4.2-2). */
@Getter
@Setter
@Entity
@Table(name = "enquiry_history")
public class EnquiryHistoryEntry {

    public static final String STATUS = "STATUS";
    public static final String ASSIGNMENT = "ASSIGNMENT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "enquiry_id", nullable = false, updatable = false)
    private Long enquiryId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "actor_user_id", updatable = false)
    private Long actorUserId;

    /** The staff member's display name at the time. */
    @Column(name = "actor_label", nullable = false, length = 100, updatable = false)
    private String actorLabel;

    @Column(nullable = false, length = 20, updatable = false)
    private String kind;

    @Column(name = "from_value", length = 100, updatable = false)
    private String fromValue;

    @Column(name = "to_value", length = 100, updatable = false)
    private String toValue;

    @Column(length = 300, updatable = false)
    private String note;
}
