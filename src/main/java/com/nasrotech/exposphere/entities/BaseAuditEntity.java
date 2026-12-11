package com.nasrotech.exposphere.entities;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import lombok.Getter;
import lombok.Setter;

/**
 * Audit columns shared by every table. Extend this instead of repeating the four columns.
 * Timestamps are set automatically; createdBy / modifiedBy are for the service layer to fill
 * with the calling user once the application has authentication.
 */
@Getter
@Setter
@MappedSuperclass
public abstract class BaseAuditEntity {

    @Column(name = "created_by", length = 150, updatable = false)
    private String createdBy;

    @Column(name = "created_on", nullable = false, updatable = false)
    private LocalDateTime createdOn;

    @Column(name = "modified_by", length = 150)
    private String modifiedBy;

    @Column(name = "modified_on")
    private LocalDateTime modifiedOn;

    @PrePersist
    void onCreate() {
        this.createdOn = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        this.modifiedOn = LocalDateTime.now();
    }
}
