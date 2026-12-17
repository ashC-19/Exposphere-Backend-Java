package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.models.ContentModels.AdminGalleryView;
import com.nasrotech.exposphere.models.ContentModels.GalleryInput;
import java.util.List;
import org.springframework.data.domain.Page;

/** Gallery images for staff (5.2): the same workflow as projects; a live image is unpublished before it changes. */
public interface GalleryService {

    Page<AdminGalleryView> list(String status, String category, Boolean featured, int page, int size);

    AdminGalleryView get(Long id);

    AdminGalleryView create(GalleryInput input);

    AdminGalleryView update(Long id, GalleryInput input);

    AdminGalleryView act(Long id, String action, Long version);

    void delete(Long id);

    void reorder(List<Long> ids);
}
