package com.nasrotech.exposphere.serviceImpl;

import static com.nasrotech.exposphere.serviceImpl.ContentSupport.actor;
import static com.nasrotech.exposphere.serviceImpl.ContentSupport.checkVersion;
import static com.nasrotech.exposphere.serviceImpl.ContentSupport.isAdmin;
import static com.nasrotech.exposphere.serviceImpl.ContentSupport.ref;
import static com.nasrotech.exposphere.serviceImpl.ContentSupport.requireAdmin;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.GalleryItem;
import com.nasrotech.exposphere.entities.MediaAsset;
import com.nasrotech.exposphere.entities.Project;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.enums.ContentAction;
import com.nasrotech.exposphere.enums.ContentStatus;
import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.exceptions.BusinessException;
import com.nasrotech.exposphere.exceptions.FieldValidationException;
import com.nasrotech.exposphere.exceptions.ResourceNotFoundException;
import com.nasrotech.exposphere.models.ContentModels.AdminGalleryView;
import com.nasrotech.exposphere.models.ContentModels.GalleryInput;
import com.nasrotech.exposphere.models.ContentModels.Permission;
import com.nasrotech.exposphere.models.ContentModels.Problem;
import com.nasrotech.exposphere.models.ContentModels.RelatedRef;
import com.nasrotech.exposphere.repositories.GalleryItemRepository;
import com.nasrotech.exposphere.repositories.MediaAssetRepository;
import com.nasrotech.exposphere.repositories.ProjectRepository;
import com.nasrotech.exposphere.service.AuditService;
import com.nasrotech.exposphere.service.GalleryService;
import com.nasrotech.exposphere.utils.ContentWorkflow;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GalleryServiceImpl implements GalleryService {

    private static final Logger log = LoggerFactory.getLogger(GalleryServiceImpl.class);

    private final GalleryItemRepository items;
    private final MediaAssetRepository assets;
    private final ProjectRepository projects;
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final AppProperties props;
    private final Clock clock;

    public GalleryServiceImpl(GalleryItemRepository items, MediaAssetRepository assets, ProjectRepository projects,
            JdbcTemplate jdbc, AuditService audit, AppProperties props, Clock clock) {
        this.items = items;
        this.assets = assets;
        this.projects = projects;
        this.jdbc = jdbc;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AdminGalleryView> list(String status, String category, Boolean featured, int page, int size) {
        Specification<GalleryItem> spec = (root, q, cb) -> {
            List<Predicate> where = new ArrayList<>();
            if (status != null && !status.isBlank()) {
                try {
                    where.add(cb.equal(root.get("status"), ContentStatus.valueOf(status.strip().toUpperCase(Locale.ROOT))));
                } catch (IllegalArgumentException e) {
                    where.add(cb.disjunction());
                }
            }
            if (category != null && !category.isBlank()) {
                where.add(cb.equal(root.get("category"), category.strip()));
            }
            if (featured != null) {
                where.add(cb.equal(root.get("featured"), featured));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
        return items.findAll(spec, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by("position", "id"))).map(this::view);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminGalleryView get(Long id) {
        return view(find(id));
    }

    @Override
    @Transactional
    public AdminGalleryView create(GalleryInput input) {
        GalleryItem item = new GalleryItem();
        apply(item, input);
        item.setCreatedBy(actor().displayName());
        item.setModifiedBy(actor().displayName());
        Integer last = jdbc.queryForObject("SELECT COALESCE(MAX(position), -1) FROM gallery_items", Integer.class);
        item.setPosition(last == null ? 0 : last + 1);
        item = items.saveAndFlush(item);
        audit.record(AuditAction.CONTENT_CREATED, "GALLERY", String.valueOf(item.getId()), null);
        return view(item);
    }

    @Override
    @Transactional
    public AdminGalleryView update(Long id, GalleryInput input) {
        GalleryItem item = find(id);
        checkVersion(input.version(), item.getVersion(), "gallery image");
        if (item.getStatus() == ContentStatus.PUBLISHED) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE, "Unpublish this image before changing it.");
        }
        if (item.getStatus() == ContentStatus.ARCHIVED) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE, "Restore this image before changing it.");
        }
        apply(item, input);
        item.setStatus(ContentStatus.DRAFT);
        item.setModifiedOn(Instant.now(clock));
        item.setModifiedBy(actor().displayName());
        item = items.saveAndFlush(item);
        audit.record(AuditAction.CONTENT_UPDATED, "GALLERY", String.valueOf(id), null);
        return view(item);
    }

    @Override
    @Transactional
    public AdminGalleryView act(Long id, String actionName, Long version) {
        ContentAction action = ContentSupport.parseAction(actionName);
        GalleryItem item = find(id);
        checkVersion(version, item.getVersion(), "gallery image");
        if (action.adminOnly()) {
            requireAdmin();
        }
        boolean live = item.getStatus() == ContentStatus.PUBLISHED;
        List<ContentAction> allowed = ContentWorkflow.allowed(item.getStatus(), live, true);
        if (!allowed.contains(action)) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE, "This image cannot be moved that way now. Possible: "
                    + allowed.stream().map(Enum::name).collect(Collectors.joining(", ")) + ".");
        }
        if (action == ContentAction.PUBLISH) {
            List<Problem> problems = problems(item);
            if (!problems.isEmpty()) {
                Map<String, String> errors = new LinkedHashMap<>();
                problems.forEach(p -> errors.putIfAbsent(p.field(), p.message()));
                throw new FieldValidationException(errors);
            }
            item.setPublishedAt(Instant.now(clock));
        }
        ContentStatus before = item.getStatus();
        item.setStatus(ContentWorkflow.next(before, action));
        item.setModifiedOn(Instant.now(clock));
        item.setModifiedBy(actor().displayName());
        item = items.saveAndFlush(item);
        audit.record(AuditAction.CONTENT_STATUS_CHANGED, "GALLERY", String.valueOf(id),
                action.name() + ": " + before.name() + " → " + item.getStatus().name());
        log.info("Gallery item {}: {}", id, action);
        return view(item);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requireAdmin();
        GalleryItem item = find(id);
        if (item.getStatus() == ContentStatus.PUBLISHED) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE, "Unpublish this image before deleting it.");
        }
        items.delete(item);
        items.flush();
        audit.record(AuditAction.CONTENT_DELETED, "GALLERY", String.valueOf(id), null);
    }

    @Override
    @Transactional
    public void reorder(List<Long> ids) {
        requireAdmin();
        if (ids == null || ids.isEmpty()) {
            throw FieldValidationException.of("ids", "Give the gallery images in their new order.");
        }
        List<Long> order = new ArrayList<>(new LinkedHashSet<>(ids));
        if (order.size() != ids.size() || order.contains(null) || items.findAllById(order).size() != order.size()) {
            throw FieldValidationException.of("ids", "The list contains unknown or repeated gallery images.");
        }
        for (int i = 0; i < order.size(); i++) {
            jdbc.update("UPDATE gallery_items SET position = ? WHERE id = ?", i, order.get(i));
        }
        List<Long> rest = jdbc.queryForList("SELECT id FROM gallery_items WHERE id <> ALL (?) ORDER BY position, id",
                Long.class, (Object) order.toArray(Long[]::new));
        for (int i = 0; i < rest.size(); i++) {
            jdbc.update("UPDATE gallery_items SET position = ? WHERE id = ?", order.size() + i, rest.get(i));
        }
        audit.record(AuditAction.CONTENT_REORDERED, "GALLERY", null, order.size() + " images");
    }

    private void apply(GalleryItem item, GalleryInput in) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (in.assetId() == null || !assets.existsById(in.assetId())) {
            errors.put("assetId", "Choose an image from the media library.");
        }
        String category = ContentSupport.category(in.category(), "category", false, errors);
        if (in.projectId() != null && !projects.existsById(in.projectId())) {
            errors.put("projectId", "Choose an existing project.");
        }
        Permission permission = ContentSupport.permission(in.permission(), errors);
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
        item.setAssetId(in.assetId());
        item.setCategory(category);
        item.setProjectId(in.projectId());
        item.setFeatured(Boolean.TRUE.equals(in.featured()));
        item.setPermissionGivenBy(permission.givenBy());
        item.setPermissionDate(permission.date());
        item.setPermissionMethod(permission.method());
        item.setPermissionNote(permission.note());
        item.setPermissionDocumentRef(permission.documentRef());
    }

    private List<Problem> problems(GalleryItem item) {
        List<Problem> problems = new ArrayList<>();
        assets.findById(item.getAssetId()).map(ContentSupport::imageProblem)
                .ifPresent(issue -> problems.add(new Problem("assetId", issue)));
        ContentSupport.permissionProblem(permissionOf(item), problems);
        if (item.isPlaceholder() && !props.getContent().isShowPlaceholders()) {
            problems.add(new Problem("placeholder", ContentSupport.placeholderMessage()));
        }
        return problems;
    }

    private AdminGalleryView view(GalleryItem item) {
        MediaAsset asset = assets.findById(item.getAssetId()).orElse(null);
        RelatedRef project = item.getProjectId() == null ? null : projects.findById(item.getProjectId())
                .map((Project p) -> new RelatedRef(p.getId(), p.getTitle(), p.getSlug(), p.getStatus().name()))
                .orElse(null);
        boolean live = item.getStatus() == ContentStatus.PUBLISHED;
        return new AdminGalleryView(item.getId(), ref(asset), asset == null ? null : asset.getCaption(),
                item.getCategory(), project, item.isFeatured(), item.getPosition(), permissionOf(item),
                item.getStatus().name(), live,
                ContentWorkflow.allowed(item.getStatus(), live, isAdmin()).stream().map(Enum::name).toList(),
                live ? List.of() : problems(item), item.isPlaceholder(), item.getVersion(), item.getModifiedOn());
    }

    private static Permission permissionOf(GalleryItem i) {
        return new Permission(i.getPermissionGivenBy(), i.getPermissionDate(), i.getPermissionMethod(),
                i.getPermissionNote(), i.getPermissionDocumentRef());
    }

    private GalleryItem find(Long id) {
        return items.findById(id).orElseThrow(() -> new ResourceNotFoundException("Gallery image not found"));
    }
}
