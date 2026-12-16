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

/** An internal note on an enquiry (4.2). Never shown to the visitor; may hold personal data: never logged. */
@Getter
@Setter
@Entity
@Table(name = "enquiry_notes")
public class EnquiryNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "enquiry_id", nullable = false, updatable = false)
    private Long enquiryId;

    @Column(name = "author_user_id", updatable = false)
    private Long authorUserId;

    @Column(name = "author_label", nullable = false, length = 100, updatable = false)
    private String authorLabel;

    @Column(nullable = false, length = 2000, updatable = false)
    private String body;

    @Column(name = "created_on", nullable = false, updatable = false)
    private Instant createdOn;
}
