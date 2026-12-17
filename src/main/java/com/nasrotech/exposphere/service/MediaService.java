package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.models.MediaAssetUpdate;
import com.nasrotech.exposphere.models.MediaAssetView;
import java.util.Optional;
import org.springframework.data.domain.Page;

/** Media library (5.1): upload, list, edit, delete and serve images. */
public interface MediaService {

    MediaAssetView upload(byte[] bytes, String originalName);

    Page<MediaAssetView> list(String query, int page, int size);

    MediaAssetView get(Long id);

    MediaAssetView update(Long id, MediaAssetUpdate update);

    void delete(Long id);

    /** A file to send: its bytes, type, and whether the public may cache it. */
    record ServedFile(byte[] bytes, String contentType, boolean isPublic) {
    }

    /**
     * Images of live content for everyone; any image for signed-in staff (Q-5.1-3); a draft project's own images
     * with its valid preview token (5.2). Empty → 404.
     */
    Optional<ServedFile> serve(String key, boolean staff, String previewToken);
}
