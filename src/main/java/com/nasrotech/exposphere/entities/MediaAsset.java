package com.nasrotech.exposphere.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

/** An image in the media library (5.1). The file is in media storage under {@code fileKey}; this is its metadata. */
@Getter
@Setter
@Entity
@Table(name = "media_assets")
public class MediaAsset extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "file_key", nullable = false, unique = true, length = 60, updatable = false)
    private String fileKey;

    /** As uploaded, for staff only: never used as a path, never logged or audited (may contain names). */
    @Column(name = "original_name", length = 255, updatable = false)
    private String originalName;

    @Column(name = "content_type", nullable = false, length = 20, updatable = false)
    private String contentType;

    @Column(nullable = false, updatable = false)
    private long bytes;

    @Column(nullable = false, updatable = false)
    private int width;

    @Column(nullable = false, updatable = false)
    private int height;

    @Column(name = "alt_text", length = 300)
    private String altText;

    @Column(length = 300)
    private String caption;

    @Column(length = 300)
    private String credit;

    @Column(name = "is_stock", nullable = false)
    private boolean stock;

    @Column(nullable = false)
    private boolean placeholder;

    @Column(name = "uploaded_by")
    private Long uploadedBy;

    @Version
    private long version;
}
