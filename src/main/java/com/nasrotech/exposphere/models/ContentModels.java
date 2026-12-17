package com.nasrotech.exposphere.models;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Requests and responses for projects and the gallery (5.2). Public records carry only what the website shows:
 * never the permission record, staff names or the working copy.
 */
public final class ContentModels {

    private ContentModels() {}

    // ---- requests ----

    public record PermissionInput(String givenBy, String date, String method, String note, String documentRef) {
    }

    public record ImageInput(Long assetId, String caption) {
    }

    public record ProjectInput(String title, String slug, String category, String shortDescription, String overview,
            String challenge, String approach, String execution, String outcome, String clientName, String location,
            String eventDate, Long coverAssetId, Boolean featured, String seoTitle, String seoDescription,
            List<String> services, List<ImageInput> images, List<Long> relatedProjectIds, PermissionInput permission,
            Long version) {
    }

    public record GalleryInput(Long assetId, String category, Long projectId, Boolean featured,
            PermissionInput permission, Long version) {
    }

    public record ActionRequest(String action, Long version) {
    }

    public record OrderRequest(List<Long> ids) {
    }

    // ---- shared pieces ----

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Permission(String givenBy, LocalDate date, String method, String note, String documentRef) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AssetRef(Long id, String url, int width, int height, String altText, boolean stock) {
    }

    public record Problem(String field, String message) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PublicImage(String url, int width, int height, String alt, String caption) {
    }

    public record ProjectLink(String slug, String title) {
    }

    // ---- admin views ----

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AdminProjectImage(AssetRef asset, String caption) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RelatedRef(Long id, String title, String slug, String status) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AdminProjectView(Long id, String title, String slug, String category, String shortDescription,
            String overview, String challenge, String approach, String execution, String outcome, String clientName,
            String location, LocalDate eventDate, AssetRef cover, boolean featured, int position, String seoTitle,
            String seoDescription, List<String> services, List<AdminProjectImage> images, List<RelatedRef> relatedProjects,
            Permission permission, String status, boolean live, Instant liveSince, boolean hasUnpublishedChanges,
            boolean slugLocked, List<String> allowedActions, List<Problem> publishProblems, boolean placeholder,
            long version, Instant createdOn, Instant modifiedOn, String modifiedBy) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AdminProjectSummary(Long id, String title, String slug, String category, String status, boolean live,
            boolean hasUnpublishedChanges, boolean featured, int position, AssetRef cover, boolean placeholder,
            Instant modifiedOn) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AdminGalleryView(Long id, AssetRef asset, String caption, String category, RelatedRef project,
            boolean featured, int position, Permission permission, String status, boolean live,
            List<String> allowedActions, List<Problem> publishProblems, boolean placeholder, long version,
            Instant modifiedOn) {
    }

    public record PreviewLink(String token, Instant expiresAt, String path) {
    }

    // ---- public views ----

    /** The live version of a project, stored as JSON when it is published. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record LiveProject(String title, String slug, String category, String shortDescription, String overview,
            String challenge, String approach, String execution, String outcome, String clientName, String location,
            LocalDate eventDate, PublicImage cover, List<PublicImage> images, List<String> services,
            List<Long> relatedIds, String seoTitle, String seoDescription, boolean featured, boolean placeholder) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PublicProjectCard(String slug, String title, String category, String shortDescription,
            PublicImage cover, String clientName, String location, LocalDate eventDate, boolean featured,
            boolean placeholder) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PublicProjectDetail(String title, String slug, String category, String shortDescription,
            String overview, String challenge, String approach, String execution, String outcome, String clientName,
            String location, LocalDate eventDate, PublicImage cover, List<PublicImage> images, List<String> services,
            String seoTitle, String seoDescription, boolean featured, boolean placeholder,
            List<PublicProjectCard> related, ProjectLink previous, ProjectLink next) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PublicGalleryItem(Long id, PublicImage image, String credit, String category, boolean featured,
            ProjectLink project, boolean placeholder) {
    }

    public record ContentSummary(long projects, long galleryImages) {
    }
}
