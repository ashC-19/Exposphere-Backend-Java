package com.nasrotech.exposphere.serviceImpl;

import static com.nasrotech.exposphere.serviceImpl.ContentSupport.actor;
import static com.nasrotech.exposphere.serviceImpl.ContentSupport.category;
import static com.nasrotech.exposphere.serviceImpl.ContentSupport.checkVersion;
import static com.nasrotech.exposphere.serviceImpl.ContentSupport.date;
import static com.nasrotech.exposphere.serviceImpl.ContentSupport.isAdmin;
import static com.nasrotech.exposphere.serviceImpl.ContentSupport.ref;
import static com.nasrotech.exposphere.serviceImpl.ContentSupport.requireAdmin;
import static com.nasrotech.exposphere.serviceImpl.ContentSupport.text;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.MediaAsset;
import com.nasrotech.exposphere.entities.Project;
import com.nasrotech.exposphere.enums.AuditAction;
import com.nasrotech.exposphere.enums.ContentAction;
import com.nasrotech.exposphere.enums.ContentStatus;
import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.exceptions.BusinessException;
import com.nasrotech.exposphere.exceptions.FieldValidationException;
import com.nasrotech.exposphere.exceptions.ResourceNotFoundException;
import com.nasrotech.exposphere.models.ContentModels.AdminProjectImage;
import com.nasrotech.exposphere.models.ContentModels.AdminProjectSummary;
import com.nasrotech.exposphere.models.ContentModels.AdminProjectView;
import com.nasrotech.exposphere.models.ContentModels.ImageInput;
import com.nasrotech.exposphere.models.ContentModels.LiveProject;
import com.nasrotech.exposphere.models.ContentModels.Permission;
import com.nasrotech.exposphere.models.ContentModels.PreviewLink;
import com.nasrotech.exposphere.models.ContentModels.Problem;
import com.nasrotech.exposphere.models.ContentModels.ProjectInput;
import com.nasrotech.exposphere.models.ContentModels.PublicImage;
import com.nasrotech.exposphere.models.ContentModels.RelatedRef;
import com.nasrotech.exposphere.repositories.MediaAssetRepository;
import com.nasrotech.exposphere.repositories.ProjectRepository;
import com.nasrotech.exposphere.service.AuditService;
import com.nasrotech.exposphere.service.ProjectService;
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
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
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
public class ProjectServiceImpl implements ProjectService {

    private static final Logger log = LoggerFactory.getLogger(ProjectServiceImpl.class);
    private static final Pattern SLUG = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final int MAX_IMAGES = 30;
    private static final int MAX_RELATED = 3;

    private final ProjectRepository projects;
    private final MediaAssetRepository assets;
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final ObjectMapper json;
    private final PreviewTokens previews;
    private final AppProperties props;
    private final Clock clock;

    public ProjectServiceImpl(ProjectRepository projects, MediaAssetRepository assets, JdbcTemplate jdbc, AuditService audit, ObjectMapper json, PreviewTokens previews, AppProperties props,
            Clock clock) {
        this.projects = projects;
        this.assets = assets;
        this.jdbc = jdbc;
        this.audit = audit;
        this.json = json;
        this.previews = previews;
        this.props = props;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- reading

    @Override
    @Transactional(readOnly = true)
    public Page<AdminProjectSummary> list(String status, String categoryFilter, Boolean featured, String query, int page,
            int size) {
        Specification<Project> spec = (root, q, cb) -> {
            List<Predicate> where = new ArrayList<>();
            if (status != null && !status.isBlank()) {
                try {
                    where.add(cb.equal(root.get("status"), ContentStatus.valueOf(status.strip().toUpperCase(Locale.ROOT))));
                } catch (IllegalArgumentException e) {
                    where.add(cb.disjunction());
                }
            }
            if (categoryFilter != null && !categoryFilter.isBlank()) {
                where.add(cb.equal(root.get("category"), categoryFilter.strip()));
            }
            if (featured != null) {
                where.add(cb.equal(root.get("featured"), featured));
            }
            if (query != null && !query.isBlank()) {
                String like = "%" + query.strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%")
                        .replace("_", "\\_") + "%";
                where.add(cb.or(cb.like(cb.lower(root.get("title")), like, '\\'),
                        cb.like(cb.lower(root.get("slug")), like, '\\')));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by("position", "id"));
        Page<Project> found = projects.findAll(spec, request);
        Map<Long, MediaAsset> covers = assetsById(found.stream().map(Project::getCoverAssetId).toList());
        return found.map(p -> new AdminProjectSummary(p.getId(), p.getTitle(), p.getSlug(), p.getCategory(),
                p.getStatus().name(), p.isLive(), unpublishedChanges(p), p.isFeatured(), p.getPosition(),
                ref(covers.get(p.getCoverAssetId())), p.isPlaceholder(), p.getModifiedOn()));
    }

    @Override
    @Transactional(readOnly = true)
    public AdminProjectView get(Long id) {
        return view(find(id));
    }

    // ---------------------------------------------------------------- changes

    @Override
    @Transactional
    public AdminProjectView create(ProjectInput input) {
        Project project = new Project();
        Children children = apply(project, input);
        project.setCreatedBy(actor().displayName());
        project.setModifiedBy(actor().displayName());
        Integer last = jdbc.queryForObject("SELECT COALESCE(MAX(position), -1) FROM projects", Integer.class);
        project.setPosition(last == null ? 0 : last + 1);
        project = projects.saveAndFlush(project);
        writeChildren(project.getId(), children);
        audit.record(AuditAction.CONTENT_CREATED, "PROJECT", String.valueOf(project.getId()), null);
        log.info("Project created: {}", project.getId());
        return view(project);
    }

    @Override
    @Transactional
    public AdminProjectView update(Long id, ProjectInput input) {
        Project project = find(id);
        checkVersion(input.version(), project.getVersion(), "project");
        if (project.getStatus() == ContentStatus.ARCHIVED) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE, "Restore this project before changing it.");
        }
        Children children = apply(project, input);
        // Any change after submission needs a new review; a live project keeps its live version meanwhile (TC-5.2-04).
        project.setStatus(ContentStatus.DRAFT);
        project.setModifiedOn(Instant.now(clock));
        project.setModifiedBy(actor().displayName());
        project = projects.saveAndFlush(project);
        writeChildren(project.getId(), children);
        audit.record(AuditAction.CONTENT_UPDATED, "PROJECT", String.valueOf(id), null);
        return view(project);
    }

    @Override
    @Transactional
    public AdminProjectView act(Long id, String actionName, Long version) {
        ContentAction action = ContentSupport.parseAction(actionName);
        Project project = find(id);
        checkVersion(version, project.getVersion(), "project");
        if (action.adminOnly()) {
            requireAdmin();
        }
        List<ContentAction> allowed = ContentWorkflow.allowed(project.getStatus(), project.isLive(), true);
        if (!allowed.contains(action)) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE, "This project cannot be moved that way now. Possible: "
                    + allowed.stream().map(Enum::name).collect(Collectors.joining(", ")) + ".");
        }
        ContentStatus before = project.getStatus();
        switch (action) {
            case PUBLISH -> publish(project);
            case UNPUBLISH, ARCHIVE -> takeOffline(project);
            default -> { }
        }
        project.setStatus(ContentWorkflow.next(before, action));
        project.setModifiedOn(Instant.now(clock));
        project.setModifiedBy(actor().displayName());
        project = projects.saveAndFlush(project);
        audit.record(AuditAction.CONTENT_STATUS_CHANGED, "PROJECT", String.valueOf(id),
                action.name() + ": " + before.name() + " → " + project.getStatus().name());
        log.info("Project {}: {}", id, action);
        return view(project);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requireAdmin();
        Project project = find(id);
        if (project.isLive()) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE, "Unpublish this project before deleting it.");
        }
        projects.delete(project);
        projects.flush();
        audit.record(AuditAction.CONTENT_DELETED, "PROJECT", String.valueOf(id), null);
        log.info("Project deleted: {}", id);
    }

    @Override
    @Transactional
    public void reorder(List<Long> ids) {
        requireAdmin();
        List<Long> order = checkedOrder(ids, "projects");
        reposition(order);
        audit.record(AuditAction.CONTENT_REORDERED, "PROJECT", null, order.size() + " projects");
    }

    @Override
    @Transactional
    public PreviewLink previewLink(Long id) {
        Project project = find(id);
        Instant expires = previews.defaultExpiry();
        String token = previews.issue(project.getId(), expires);
        audit.record(AuditAction.CONTENT_PREVIEW_LINK, "PROJECT", String.valueOf(id), null);
        return new PreviewLink(token, expires, "/preview/our-work/" + project.getSlug() + "?token=" + token);
    }

    // ---------------------------------------------------------------- rules

    /** Field checks (TC-5.2-01); fills the entity and returns the child rows to write. */
    private Children apply(Project p, ProjectInput in) {
        Map<String, String> errors = new LinkedHashMap<>();
        String title = text(in.title(), "title", 150, true, errors);
        String slug = text(in.slug(), "slug", 120, true, errors);
        if (slug != null && !errors.containsKey("slug")) {
            if (!SLUG.matcher(slug).matches()) {
                errors.put("slug", "Use lower-case letters, numbers and single hyphens, for example annual-summit-2026.");
            } else if (p.getPublishedAt() != null && !slug.equals(p.getSlug())) {
                errors.put("slug", "The address cannot change once the project has been published.");
            } else if (p.getId() == null ? projects.existsBySlug(slug) : projects.existsBySlugAndIdNot(slug, p.getId())) {
                errors.put("slug", "Another project already uses this address.");
            }
        }
        String cat = category(in.category(), "category", true, errors);
        String shortDescription = text(in.shortDescription(), "shortDescription", 300, true, errors);
        String overview = text(in.overview(), "overview", 1500, false, errors);
        String challenge = text(in.challenge(), "challenge", 3000, false, errors);
        String approach = text(in.approach(), "approach", 3000, false, errors);
        String execution = text(in.execution(), "execution", 3000, false, errors);
        String outcome = text(in.outcome(), "outcome", 3000, false, errors);
        String clientName = text(in.clientName(), "clientName", 150, false, errors);
        String location = text(in.location(), "location", 150, false, errors);
        var eventDate = date(in.eventDate(), "eventDate", errors);
        String seoTitle = text(in.seoTitle(), "seoTitle", 70, false, errors);
        String seoDescription = text(in.seoDescription(), "seoDescription", 160, false, errors);

        Set<Long> knownAssets = new java.util.HashSet<>();
        List<Long> wantedAssets = new ArrayList<>();
        if (in.coverAssetId() != null) {
            wantedAssets.add(in.coverAssetId());
        }
        List<ImageInput> images = in.images() == null ? List.of() : in.images();
        images.stream().filter(Objects::nonNull).map(ImageInput::assetId).filter(Objects::nonNull).forEach(wantedAssets::add);
        assets.findAllById(wantedAssets).forEach(a -> knownAssets.add(a.getId()));
        if (in.coverAssetId() != null && !knownAssets.contains(in.coverAssetId())) {
            errors.put("coverAssetId", "Choose a cover image from the media library.");
        }

        List<String> services = new ArrayList<>();
        for (String s : in.services() == null ? List.<String>of() : in.services()) {
            String trimmed = s == null ? "" : s.strip();
            if (!ContentSupport.CATEGORIES.contains(trimmed)) {
                errors.putIfAbsent("services", "Choose related services from the list.");
            } else if (!services.contains(trimmed)) {
                services.add(trimmed);
            }
        }

        List<ImageInput> cleanImages = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();
        if (images.size() > MAX_IMAGES) {
            errors.putIfAbsent("images", "Use " + MAX_IMAGES + " images or fewer.");
        }
        for (ImageInput image : images) {
            if (image == null || image.assetId() == null || !knownAssets.contains(image.assetId())) {
                errors.putIfAbsent("images", "Choose the images from the media library.");
                continue;
            }
            if (!seen.add(image.assetId())) {
                errors.putIfAbsent("images", "Each image can appear once.");
                continue;
            }
            cleanImages.add(new ImageInput(image.assetId(), text(image.caption(), "images", 300, false, errors)));
        }

        List<Long> related = new ArrayList<>();
        for (Long relatedId : in.relatedProjectIds() == null ? List.<Long>of() : in.relatedProjectIds()) {
            if (relatedId == null || relatedId.equals(p.getId()) || !projects.existsById(relatedId)) {
                errors.putIfAbsent("relatedProjectIds", "Choose other existing projects.");
            } else if (!related.contains(relatedId)) {
                related.add(relatedId);
            }
        }
        if (related.size() > MAX_RELATED) {
            errors.putIfAbsent("relatedProjectIds", "Choose up to " + MAX_RELATED + " related projects.");
        }
        Permission permission = ContentSupport.permission(in.permission(), errors);
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
        p.setTitle(title);
        p.setSlug(slug);
        p.setCategory(cat);
        p.setShortDescription(shortDescription);
        p.setOverview(overview);
        p.setChallenge(challenge);
        p.setApproach(approach);
        p.setExecution(execution);
        p.setOutcome(outcome);
        p.setClientName(clientName);
        p.setLocation(location);
        p.setEventDate(eventDate);
        p.setCoverAssetId(in.coverAssetId());
        p.setFeatured(Boolean.TRUE.equals(in.featured()));
        p.setSeoTitle(seoTitle);
        p.setSeoDescription(seoDescription);
        p.setPermissionGivenBy(permission.givenBy());
        p.setPermissionDate(permission.date());
        p.setPermissionMethod(permission.method());
        p.setPermissionNote(permission.note());
        p.setPermissionDocumentRef(permission.documentRef());
        return new Children(services, cleanImages, related);
    }

    /** What still stops publishing (TC-5.2-03), shown in the editor and returned when publishing is refused. */
    private List<Problem> problems(Project p, List<AdminProjectImage> images) {
        List<Problem> problems = new ArrayList<>();
        MediaAsset cover = p.getCoverAssetId() == null ? null : assets.findById(p.getCoverAssetId()).orElse(null);
        if (cover == null) {
            problems.add(new Problem("coverAssetId", "Choose a cover image."));
        } else {
            String issue = ContentSupport.imageProblem(cover);
            if (issue != null) {
                problems.add(new Problem("coverAssetId", "Cover image: " + issue));
            }
        }
        List<Long> ids = images.stream().map(i -> i.asset().id()).toList();
        assets.findAllById(ids).stream().map(ContentSupport::imageProblem).filter(Objects::nonNull).findFirst()
                .ifPresent(issue -> problems.add(new Problem("images", "Case-study images: " + issue)));
        ContentSupport.permissionProblem(permissionOf(p), problems);
        if (p.isPlaceholder() && !props.getContent().isShowPlaceholders()) {
            problems.add(new Problem("placeholder", ContentSupport.placeholderMessage()));
        }
        return problems;
    }

    private void publish(Project p) {
        List<AdminProjectImage> images = images(p.getId());
        List<Problem> problems = problems(p, images);
        if (!problems.isEmpty()) {
            Map<String, String> errors = new LinkedHashMap<>();
            problems.forEach(pr -> errors.putIfAbsent(pr.field(), pr.message()));
            throw new FieldValidationException(errors);
        }
        makeLive(p, images);
    }

    /** Takes the live snapshot (no rule checks: publish() checks first; the development seed uses it directly). */
    void makeLive(Project p) {
        makeLive(p, images(p.getId()));
    }

    private void makeLive(Project p, List<AdminProjectImage> images) {
        Map<Long, MediaAsset> byId = assetsById(images.stream().map(i -> i.asset().id()).toList());
        MediaAsset cover = assets.findById(p.getCoverAssetId()).orElseThrow();
        List<PublicImage> publicImages = images.stream()
                .map(i -> ContentSupport.image(byId.get(i.asset().id()), i.caption(), null)).toList();
        List<Long> related = jdbc.queryForList(
                "SELECT related_project_id FROM project_related WHERE project_id = ? ORDER BY position",
                Long.class, p.getId());
        LiveProject live = new LiveProject(p.getTitle(), p.getSlug(), p.getCategory(), p.getShortDescription(),
                p.getOverview(), p.getChallenge(), p.getApproach(), p.getExecution(), p.getOutcome(), p.getClientName(),
                p.getLocation(), p.getEventDate(), ContentSupport.image(cover, null, null), publicImages,
                services(p.getId()), related, p.getSeoTitle(), p.getSeoDescription(), p.isFeatured(), p.isPlaceholder());
        try {
            p.setLiveSnapshot(json.writeValueAsString(live));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        p.setLiveSince(Instant.now(clock));
        if (p.getPublishedAt() == null) {
            p.setPublishedAt(p.getLiveSince());
        }
        jdbc.update("DELETE FROM project_live_assets WHERE project_id = ?", p.getId());
        Set<Long> liveAssets = new LinkedHashSet<>();
        liveAssets.add(cover.getId());
        liveAssets.addAll(byId.keySet());
        for (Long assetId : liveAssets) {
            jdbc.update("INSERT INTO project_live_assets (project_id, asset_id) VALUES (?, ?)", p.getId(), assetId);
        }
    }

    private void takeOffline(Project p) {
        p.setLiveSnapshot(null);
        p.setLiveSince(null);
        jdbc.update("DELETE FROM project_live_assets WHERE project_id = ?", p.getId());
    }

    // ---------------------------------------------------------------- order

    private List<Long> checkedOrder(List<Long> ids, String what) {
        if (ids == null || ids.isEmpty()) {
            throw FieldValidationException.of("ids", "Give the " + what + " in their new order.");
        }
        List<Long> order = new ArrayList<>(new LinkedHashSet<>(ids));
        if (order.size() != ids.size() || order.contains(null) || projects.findAllById(order).size() != order.size()) {
            throw FieldValidationException.of("ids", "The list contains unknown or repeated " + what + ".");
        }
        return order;
    }

    private void reposition(List<Long> order) {
        for (int i = 0; i < order.size(); i++) {
            jdbc.update("UPDATE projects SET position = ? WHERE id = ?", i, order.get(i));
        }
        // Projects not in the list keep their relative order after the listed ones.
        List<Long> rest = jdbc.queryForList("SELECT id FROM projects WHERE id <> ALL (?) ORDER BY position, id",
                Long.class, (Object) order.toArray(Long[]::new));
        for (int i = 0; i < rest.size(); i++) {
            jdbc.update("UPDATE projects SET position = ? WHERE id = ?", order.size() + i, rest.get(i));
        }
    }

    // ---------------------------------------------------------------- views

    private AdminProjectView view(Project p) {
        List<AdminProjectImage> images = images(p.getId());
        MediaAsset cover = p.getCoverAssetId() == null ? null : assets.findById(p.getCoverAssetId()).orElse(null);
        List<RelatedRef> related = jdbc.query("""
                SELECT p.id, p.title, p.slug, p.status FROM project_related r JOIN projects p ON p.id = r.related_project_id
                WHERE r.project_id = ? ORDER BY r.position
                """, (rs, i) -> new RelatedRef(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)),
                p.getId());
        boolean admin = isAdmin();
        return new AdminProjectView(p.getId(), p.getTitle(), p.getSlug(), p.getCategory(), p.getShortDescription(),
                p.getOverview(), p.getChallenge(), p.getApproach(), p.getExecution(), p.getOutcome(), p.getClientName(),
                p.getLocation(), p.getEventDate(), ref(cover), p.isFeatured(), p.getPosition(), p.getSeoTitle(),
                p.getSeoDescription(), services(p.getId()), images, related, permissionOf(p), p.getStatus().name(),
                p.isLive(), p.getLiveSince(), unpublishedChanges(p), p.getPublishedAt() != null,
                ContentWorkflow.allowed(p.getStatus(), p.isLive(), admin).stream().map(Enum::name).toList(),
                problems(p, images), p.isPlaceholder(), p.getVersion(), p.getCreatedOn(), p.getModifiedOn(), p.getModifiedBy());
    }

    private List<AdminProjectImage> images(Long projectId) {
        List<Object[]> rows = jdbc.query(
                "SELECT asset_id, caption FROM project_images WHERE project_id = ? ORDER BY position",
                (rs, i) -> new Object[] {rs.getLong(1), rs.getString(2)}, projectId);
        Map<Long, MediaAsset> byId = assetsById(rows.stream().map(r -> (Long) r[0]).toList());
        return rows.stream().filter(r -> byId.containsKey((Long) r[0]))
                .map(r -> new AdminProjectImage(ref(byId.get((Long) r[0])), (String) r[1])).toList();
    }

    private List<String> services(Long projectId) {
        return jdbc.queryForList("SELECT service_slug FROM project_services WHERE project_id = ? ORDER BY service_slug",
                String.class, projectId);
    }

    void writeChildren(Long id, Children c) {
        jdbc.update("DELETE FROM project_services WHERE project_id = ?", id);
        jdbc.update("DELETE FROM project_images WHERE project_id = ?", id);
        jdbc.update("DELETE FROM project_related WHERE project_id = ?", id);
        for (String s : c.services()) {
            jdbc.update("INSERT INTO project_services (project_id, service_slug) VALUES (?, ?)", id, s);
        }
        for (int i = 0; i < c.images().size(); i++) {
            jdbc.update("INSERT INTO project_images (project_id, asset_id, position, caption) VALUES (?, ?, ?, ?)", id,
                    c.images().get(i).assetId(), i, c.images().get(i).caption());
        }
        for (int i = 0; i < c.related().size(); i++) {
            jdbc.update("INSERT INTO project_related (project_id, related_project_id, position) VALUES (?, ?, ?)", id,
                    c.related().get(i), i);
        }
    }

    private static boolean unpublishedChanges(Project p) {
        return p.isLive() && p.getStatus() != ContentStatus.PUBLISHED;
    }

    private static Permission permissionOf(Project p) {
        return new Permission(p.getPermissionGivenBy(), p.getPermissionDate(), p.getPermissionMethod(),
                p.getPermissionNote(), p.getPermissionDocumentRef());
    }

    private Map<Long, MediaAsset> assetsById(List<Long> ids) {
        List<Long> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        return wanted.isEmpty() ? Map.of()
                : assets.findAllById(wanted).stream().collect(Collectors.toMap(MediaAsset::getId, Function.identity()));
    }

    private Project find(Long id) {
        return projects.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
    }

    record Children(List<String> services, List<ImageInput> images, List<Long> related) {
    }
}
