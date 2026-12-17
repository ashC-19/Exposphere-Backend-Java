package com.nasrotech.exposphere.entities;

import com.nasrotech.exposphere.enums.ContentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/** An image on the Gallery page (5.1, 5.2). Live while Published; changes need unpublishing first. */
@Getter
@Setter
@Entity
@Table(name = "gallery_items")
public class GalleryItem extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "asset_id", nullable = false)
    private Long assetId;

    @Column(length = 60)
    private String category;

    @Column(name = "project_id")
    private Long projectId;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private boolean featured;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ContentStatus status = ContentStatus.DRAFT;

    @Column(name = "permission_given_by", length = 150)
    private String permissionGivenBy;

    @Column(name = "permission_date")
    private LocalDate permissionDate;

    @Column(name = "permission_method", length = 20)
    private String permissionMethod;

    @Column(name = "permission_note", length = 500)
    private String permissionNote;

    @Column(name = "permission_document_ref", length = 200)
    private String permissionDocumentRef;

    @Column(nullable = false)
    private boolean placeholder;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Version
    private long version;
}
