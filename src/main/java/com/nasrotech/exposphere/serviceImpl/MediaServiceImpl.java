package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.AdminUser;
import com.nasrotech.exposphere.entities.MediaAsset;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.exceptions.ConflictException;
import com.nasrotech.exposphere.exceptions.FieldValidationException;
import com.nasrotech.exposphere.exceptions.ResourceNotFoundException;
import com.nasrotech.exposphere.models.MediaAssetUpdate;
import com.nasrotech.exposphere.models.MediaAssetView;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import com.nasrotech.exposphere.repositories.MediaAssetRepository;
import com.nasrotech.exposphere.security.AdminPrincipal;
import com.nasrotech.exposphere.service.AuditService;
import com.nasrotech.exposphere.service.MediaService;
import com.nasrotech.exposphere.service.MediaStorage;
import com.nasrotech.exposphere.utils.ImageProcessor;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Media library (5.1). Uploads are checked by {@link ImageProcessor}; files are written to storage and removed again
 * if the database work does not commit. Logs and audit carry only the asset id and size, never file names (TC-5.1-09).
 */
@Service
public class MediaServiceImpl implements MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaServiceImpl.class);
    private static final int TEXT_LIMIT = 300;

    private final MediaAssetRepository assets;
    private final AdminUserRepository users;
    private final MediaStorage storage;
    private final AuditService audit;
    private final JdbcTemplate jdbc;
    private final ImageProcessor processor;

    private final PreviewTokens previews;

    public MediaServiceImpl(MediaAssetRepository assets, AdminUserRepository users, MediaStorage storage,
            AuditService audit, JdbcTemplate jdbc, AppProperties props, PreviewTokens previews) {
        this.previews = previews;
        this.assets = assets;
        this.users = users;
        this.storage = storage;
        this.audit = audit;
        this.jdbc = jdbc;
        AppProperties.Media media = props.getMedia();
        this.processor = new ImageProcessor(media.getMaxBytes(), media.getMaxSide(), media.getMinLongSide());
    }

    @Override
    @Transactional
    public MediaAssetView upload(byte[] bytes, String originalName) {
        ImageProcessor.Result image = processor.process(bytes);
        String key = UUID.randomUUID().toString().replace("-", "") + "." + image.extension();
        storage.save(key, image.bytes());
        afterRollback(() -> storage.delete(key)); // never leave a file without its record

        AdminPrincipal actor = actor();
        MediaAsset asset = new MediaAsset();
        asset.setFileKey(key);
        asset.setOriginalName(clip(originalName, 255));
        asset.setContentType(image.contentType());
        asset.setBytes(image.bytes().length);
        asset.setWidth(image.width());
        asset.setHeight(image.height());
        asset.setUploadedBy(actor.id());
        asset.setCreatedBy(actor.email());
        assets.saveAndFlush(asset);
        audit.record(AuditAction.MEDIA_UPLOADED, "MEDIA", String.valueOf(asset.getId()),
                image.contentType() + ", " + image.bytes().length + " bytes, " + image.width() + "x" + image.height());
        log.info("Media uploaded: asset {}, {} bytes", asset.getId(), image.bytes().length);
        return view(asset);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<MediaAssetView> list(String query, int page, int size) {
        String q = query == null || query.isBlank() ? null
                : "%" + query.trim().toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdOn").and(Sort.by(Sort.Direction.DESC, "id")));
        return assets.search(q, request).map(this::view);
    }

    @Override
    @Transactional(readOnly = true)
    public MediaAssetView get(Long id) {
        return view(find(id));
    }

    @Override
    @Transactional
    public MediaAssetView update(Long id, MediaAssetUpdate update) {
        MediaAsset asset = find(id);
        Map<String, String> errors = new LinkedHashMap<>();
        String alt = text(update.altText(), "altText", errors);
        String caption = text(update.caption(), "caption", errors);
        String credit = text(update.credit(), "credit", errors);
        if (update.version() == null) {
            errors.put("version", "The version is missing. Reload and try again.");
        }
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
        if (asset.getVersion() != update.version()) {
            throw new ConflictException(ErrorCode.CONCURRENT_CHANGE,
                    "Someone else changed this image. Reload it and try again.");
        }
        asset.setAltText(alt);
        asset.setCaption(caption);
        asset.setCredit(credit);
        if (update.stock() != null) {
            asset.setStock(update.stock());
        }
        asset.setModifiedBy(actor().email());
        assets.saveAndFlush(asset);
        audit.record(AuditAction.MEDIA_UPDATED, "MEDIA", String.valueOf(id), null);
        return view(asset);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        MediaAsset asset = find(id);
        usedBy(id).ifPresent(record -> {
            throw new ConflictException(ErrorCode.DUPLICATE_RESOURCE,
                    "This image is in use by " + record + ". Remove it there first.");
        });
        assets.delete(asset);
        assets.flush();
        String key = asset.getFileKey();
        afterCommit(() -> storage.delete(key));
        audit.record(AuditAction.MEDIA_DELETED, "MEDIA", String.valueOf(id), null);
        log.info("Media deleted: asset {}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ServedFile> serve(String key, boolean staff, String previewToken) {
        if (!MediaStorage.isValidKey(key)) {
            return Optional.empty();
        }
        return assets.findByFileKey(key).flatMap(asset -> {
            boolean published = isPublished(asset.getId());
            if (!published && !staff && !previewAllows(previewToken, asset.getId())) {
                return Optional.empty();
            }
            return storage.read(key).map(bytes -> new ServedFile(bytes, asset.getContentType(), published));
        });
    }

    /** True when the live version of a project (5.2) or a published gallery item uses the image. */
    private boolean isPublished(Long assetId) {
        Boolean used = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM project_live_assets WHERE asset_id = ?)
                    OR EXISTS (SELECT 1 FROM gallery_items WHERE asset_id = ? AND status = 'PUBLISHED')
                """, Boolean.class, assetId, assetId);
        return Boolean.TRUE.equals(used);
    }

    /** A valid preview link (5.2) opens the images of its own project's working copy, and nothing else. */
    private boolean previewAllows(String token, Long assetId) {
        if (token == null || token.isEmpty()) {
            return false;
        }
        return previews.verify(token).map(projectId -> Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM projects WHERE id = ? AND cover_asset_id = ?)
                    OR EXISTS (SELECT 1 FROM project_images WHERE project_id = ? AND asset_id = ?)
                """, Boolean.class, projectId, assetId, projectId, assetId))).orElse(false);
    }

    /** The first record that uses the image, named for staff, if any. */
    private Optional<String> usedBy(Long assetId) {
        List<String> projects = jdbc.queryForList("""
                SELECT title FROM projects WHERE cover_asset_id = ?
                UNION SELECT p.title FROM project_images i JOIN projects p ON p.id = i.project_id WHERE i.asset_id = ?
                UNION SELECT p.title FROM project_live_assets l JOIN projects p ON p.id = l.project_id WHERE l.asset_id = ?
                LIMIT 1
                """, String.class, assetId, assetId, assetId);
        if (!projects.isEmpty()) {
            return Optional.of("project \"" + projects.get(0) + "\"");
        }
        List<Long> gallery = jdbc.queryForList("SELECT id FROM gallery_items WHERE asset_id = ? LIMIT 1", Long.class,
                assetId);
        return gallery.isEmpty() ? Optional.empty() : Optional.of("gallery image #" + gallery.get(0));
    }

    private MediaAsset find(Long id) {
        return assets.findById(id).orElseThrow(() -> new ResourceNotFoundException("Image not found"));
    }

    private MediaAssetView view(MediaAsset a) {
        String uploader = a.getUploadedBy() == null ? null
                : users.findById(a.getUploadedBy()).map(AdminUser::getDisplayName).orElse(null);
        return new MediaAssetView(a.getId(), a.getFileKey(), "/media/" + a.getFileKey(), a.getContentType(),
                a.getBytes(), a.getWidth(), a.getHeight(), a.getAltText(), a.getCaption(), a.getCredit(), a.isStock(),
                a.isPlaceholder(), a.getOriginalName(), uploader, a.getCreatedOn(), a.getVersion());
    }

    private static String text(String value, String field, Map<String, String> errors) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.length() > TEXT_LIMIT) {
            errors.put(field, "Use " + TEXT_LIMIT + " characters or fewer.");
        }
        return trimmed;
    }

    private static String clip(String value, int max) {
        if (value == null) {
            return null;
        }
        String name = value.replaceAll("[\\p{Cntrl}]", "").strip();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        name = name.substring(slash + 1); // never a path
        return name.isEmpty() ? null : name.length() > max ? name.substring(0, max) : name;
    }

    private static AdminPrincipal actor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AdminPrincipal principal) {
            return principal;
        }
        throw new IllegalStateException("No signed-in staff member");
    }

    private static void afterRollback(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    action.run();
                }
            }
        });
    }

    private static void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
