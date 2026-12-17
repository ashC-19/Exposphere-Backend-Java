package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.models.ContentModels.ContentSummary;
import com.nasrotech.exposphere.models.ContentModels.PublicGalleryItem;
import com.nasrotech.exposphere.models.ContentModels.PublicProjectCard;
import com.nasrotech.exposphere.models.ContentModels.PublicProjectDetail;
import org.springframework.data.domain.Page;

/** What the website reads (5.2): live records only, never permission records or working copies. */
public interface PublicContentService {

    Page<PublicProjectCard> projects(String category, Boolean featured, String service, int page, int size);

    PublicProjectDetail project(String slug);

    Page<PublicGalleryItem> gallery(String category, Boolean featured, int page, int size);

    ContentSummary summary();

    /** Whether the website shows this project now (live, and not a placeholder unless placeholders are shown). */
    boolean isPublishedProject(String slug);

    /** The working copy of one project for a valid preview token; 404 otherwise. */
    PublicProjectDetail preview(String slug, String token);
}
