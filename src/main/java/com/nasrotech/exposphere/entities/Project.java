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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A project / case study (5.1, 5.2). The columns are the working copy staff edit; {@code liveSnapshot} is what the
 * website shows, taken when the project was last published. Services, images and related projects are in their own
 * tables (handled by the service with SQL).
 */
@Getter
@Setter
@Entity
@Table(name = "projects")
public class Project extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, unique = true, length = 120)
    private String slug;

    @Column(nullable = false, length = 60)
    private String category;

    @Column(name = "short_description", nullable = false, length = 300)
    private String shortDescription;

    @Column(length = 1500)
    private String overview;

    @Column(length = 3000)
    private String challenge;

    @Column(length = 3000)
    private String approach;

    @Column(length = 3000)
    private String execution;

    @Column(length = 3000)
    private String outcome;

    @Column(name = "client_name", length = 150)
    private String clientName;

    @Column(length = 150)
    private String location;

    @Column(name = "event_date")
    private LocalDate eventDate;

    @Column(name = "cover_asset_id")
    private Long coverAssetId;

    @Column(nullable = false)
    private boolean featured;

    @Column(nullable = false)
    private int position;

    @Column(name = "seo_title", length = 70)
    private String seoTitle;

    @Column(name = "seo_description", length = 160)
    private String seoDescription;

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

    /** First publication; once set, the slug no longer changes (redirects are Phase 6). */
    @Column(name = "published_at")
    private Instant publishedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "live_snapshot", columnDefinition = "jsonb")
    private String liveSnapshot;

    @Column(name = "live_since")
    private Instant liveSince;

    @Version
    private long version;

    public boolean isLive() {
        return liveSnapshot != null;
    }
}
