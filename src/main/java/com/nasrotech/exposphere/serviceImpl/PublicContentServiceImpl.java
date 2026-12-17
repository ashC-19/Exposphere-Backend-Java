package com.nasrotech.exposphere.serviceImpl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.MediaAsset;
import com.nasrotech.exposphere.entities.Project;
import com.nasrotech.exposphere.exceptions.ResourceNotFoundException;
import com.nasrotech.exposphere.models.ContentModels.ContentSummary;
import com.nasrotech.exposphere.models.ContentModels.LiveProject;
import com.nasrotech.exposphere.models.ContentModels.ProjectLink;
import com.nasrotech.exposphere.models.ContentModels.PublicGalleryItem;
import com.nasrotech.exposphere.models.ContentModels.PublicImage;
import com.nasrotech.exposphere.models.ContentModels.PublicProjectCard;
import com.nasrotech.exposphere.models.ContentModels.PublicProjectDetail;
import com.nasrotech.exposphere.repositories.MediaAssetRepository;
import com.nasrotech.exposphere.repositories.ProjectRepository;
import com.nasrotech.exposphere.service.PublicContentService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The website's read side (5.2). Projects come from their live snapshot; placeholder records appear only where the
 * development setting allows them (X5-1).
 */
@Service
public class PublicContentServiceImpl implements PublicContentService {

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final AppProperties props;
    private final PreviewTokens previews;
    private final ProjectRepository projects;
    private final MediaAssetRepository assets;

    public PublicContentServiceImpl(JdbcTemplate jdbc, ObjectMapper json, AppProperties props, PreviewTokens previews,
            ProjectRepository projects, MediaAssetRepository assets) {
        this.jdbc = jdbc;
        this.json = json;
        this.props = props;
        this.previews = previews;
        this.projects = projects;
        this.assets = assets;
    }

    private boolean showPlaceholders() {
        return props.getContent().isShowPlaceholders();
    }

    // Live projects: a snapshot exists; placeholders only when allowed.
    private String liveWhere() {
        return " live_snapshot IS NOT NULL" + (showPlaceholders() ? "" : " AND placeholder = FALSE");
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PublicProjectCard> projects(String category, Boolean featured, String service, int page, int size) {
        StringBuilder where = new StringBuilder(liveWhere());
        List<Object> args = new ArrayList<>();
        if (category != null && !category.isBlank()) {
            where.append(" AND category = ?");
            args.add(category.strip());
        }
        if (featured != null) {
            where.append(" AND featured = ?");
            args.add(featured);
        }
        if (service != null && !service.isBlank()) {
            where.append(" AND (category = ? OR jsonb_exists(live_snapshot -> 'services', ?))");
            args.add(service.strip());
            args.add(service.strip());
        }
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Long total = jdbc.queryForObject("SELECT count(*) FROM projects WHERE" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(request.getPageSize());
        pageArgs.add(request.getOffset());
        List<PublicProjectCard> cards = jdbc.query(
                "SELECT live_snapshot FROM projects WHERE" + where + " ORDER BY position, id LIMIT ? OFFSET ?",
                (rs, i) -> card(read(rs.getString(1))), pageArgs.toArray());
        return new PageImpl<>(cards, request, total == null ? 0 : total);
    }

    @Override
    @Transactional(readOnly = true)
    public PublicProjectDetail project(String slug) {
        List<String> found = jdbc.queryForList("SELECT live_snapshot FROM projects WHERE slug = ? AND" + liveWhere(),
                String.class, slug);
        if (found.isEmpty()) {
            throw new ResourceNotFoundException("Project not found");
        }
        LiveProject live = read(found.get(0));
        List<ProjectLink> order = jdbc.query("SELECT slug, title FROM projects WHERE" + liveWhere()
                + " ORDER BY position, id", (rs, i) -> new ProjectLink(rs.getString(1), rs.getString(2)));
        int at = -1;
        for (int i = 0; i < order.size(); i++) {
            if (order.get(i).slug().equals(slug)) {
                at = i;
            }
        }
        ProjectLink previous = at > 0 ? order.get(at - 1) : null;
        ProjectLink next = at >= 0 && at < order.size() - 1 ? order.get(at + 1) : null;
        return detail(live, related(live.relatedIds()), previous, next);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PublicGalleryItem> gallery(String category, Boolean featured, int page, int size) {
        StringBuilder where = new StringBuilder(" g.status = 'PUBLISHED'");
        if (!showPlaceholders()) {
            where.append(" AND g.placeholder = FALSE");
        }
        List<Object> args = new ArrayList<>();
        if (category != null && !category.isBlank()) {
            where.append(" AND g.category = ?");
            args.add(category.strip());
        }
        if (featured != null) {
            where.append(" AND g.featured = ?");
            args.add(featured);
        }
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Long total = jdbc.queryForObject("SELECT count(*) FROM gallery_items g WHERE" + where, Long.class,
                args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(request.getPageSize());
        pageArgs.add(request.getOffset());
        List<PublicGalleryItem> items = jdbc.query("""
                SELECT g.id, a.file_key, a.width, a.height, a.alt_text, a.caption, a.credit, g.category, g.featured,
                       g.placeholder, p.slug, p.title
                FROM gallery_items g JOIN media_assets a ON a.id = g.asset_id
                LEFT JOIN projects p ON p.id = g.project_id AND p.live_snapshot IS NOT NULL
                """ + (showPlaceholders() ? "" : " AND p.placeholder = FALSE") + " WHERE" + where
                + " ORDER BY g.position, g.id LIMIT ? OFFSET ?",
                (rs, i) -> new PublicGalleryItem(rs.getLong(1),
                        new PublicImage("/media/" + rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getString(5),
                                rs.getString(6)),
                        rs.getString(7), rs.getString(8), rs.getBoolean(9),
                        rs.getString(11) == null ? null : new ProjectLink(rs.getString(11), rs.getString(12)),
                        rs.getBoolean(10)),
                pageArgs.toArray());
        return new PageImpl<>(items, request, total == null ? 0 : total);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isPublishedProject(String slug) {
        Long count = jdbc.queryForObject("SELECT count(*) FROM projects WHERE slug = ? AND" + liveWhere(), Long.class,
                slug);
        return count != null && count > 0;
    }

    @Override
    @Transactional(readOnly = true)
    public ContentSummary summary() {
        Long projectCount = jdbc.queryForObject("SELECT count(*) FROM projects WHERE" + liveWhere(), Long.class);
        Long imageCount = jdbc.queryForObject("SELECT count(*) FROM gallery_items WHERE status = 'PUBLISHED'"
                + (showPlaceholders() ? "" : " AND placeholder = FALSE"), Long.class);
        return new ContentSummary(projectCount == null ? 0 : projectCount, imageCount == null ? 0 : imageCount);
    }

    @Override
    @Transactional(readOnly = true)
    public PublicProjectDetail preview(String slug, String token) {
        Long id = previews.verify(token).orElseThrow(() -> new ResourceNotFoundException("Preview not found"));
        Project p = projects.findById(id).filter(found -> found.getSlug().equals(slug))
                .orElseThrow(() -> new ResourceNotFoundException("Preview not found"));
        String query = "?preview=" + token;
        List<Object[]> rows = jdbc.query(
                "SELECT asset_id, caption FROM project_images WHERE project_id = ? ORDER BY position",
                (rs, i) -> new Object[] {rs.getLong(1), rs.getString(2)}, id);
        List<Long> ids = new ArrayList<>(rows.stream().map(r -> (Long) r[0]).toList());
        if (p.getCoverAssetId() != null) {
            ids.add(p.getCoverAssetId());
        }
        Map<Long, MediaAsset> byId = assets.findAllById(ids).stream()
                .collect(Collectors.toMap(MediaAsset::getId, Function.identity()));
        List<PublicImage> images = rows.stream().filter(r -> byId.containsKey((Long) r[0]))
                .map(r -> ContentSupport.image(byId.get((Long) r[0]), (String) r[1], query)).toList();
        PublicImage cover = p.getCoverAssetId() == null || !byId.containsKey(p.getCoverAssetId()) ? null
                : ContentSupport.image(byId.get(p.getCoverAssetId()), null, query);
        List<String> services = jdbc.queryForList(
                "SELECT service_slug FROM project_services WHERE project_id = ? ORDER BY service_slug", String.class, id);
        List<Long> relatedIds = jdbc.queryForList(
                "SELECT related_project_id FROM project_related WHERE project_id = ? ORDER BY position", Long.class, id);
        LiveProject draft = new LiveProject(p.getTitle(), p.getSlug(), p.getCategory(), p.getShortDescription(),
                p.getOverview(), p.getChallenge(), p.getApproach(), p.getExecution(), p.getOutcome(), p.getClientName(),
                p.getLocation(), p.getEventDate(), cover, images, services, relatedIds, p.getSeoTitle(),
                p.getSeoDescription(), p.isFeatured(), p.isPlaceholder());
        return detail(draft, related(relatedIds), null, null);
    }

    // ---------------------------------------------------------------- helpers

    private List<PublicProjectCard> related(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<Long, LiveProject> byId = jdbc.query("SELECT id, live_snapshot FROM projects WHERE id = ANY (?) AND"
                + liveWhere(), (rs, i) -> Map.entry(rs.getLong(1), read(rs.getString(2))),
                (Object) ids.toArray(Long[]::new)).stream().collect(Collectors.toMap(Map.Entry::getKey,
                Map.Entry::getValue));
        return ids.stream().map(byId::get).filter(Objects::nonNull).map(this::card).toList();
    }

    private PublicProjectCard card(LiveProject p) {
        return new PublicProjectCard(p.slug(), p.title(), p.category(), p.shortDescription(), p.cover(), p.clientName(),
                p.location(), p.eventDate(), p.featured(), p.placeholder());
    }

    private PublicProjectDetail detail(LiveProject p, List<PublicProjectCard> related, ProjectLink previous,
            ProjectLink next) {
        return new PublicProjectDetail(p.title(), p.slug(), p.category(), p.shortDescription(), p.overview(),
                p.challenge(), p.approach(), p.execution(), p.outcome(), p.clientName(), p.location(), p.eventDate(),
                p.cover(), p.images() == null ? List.of() : p.images(), p.services() == null ? List.of() : p.services(),
                p.seoTitle(), p.seoDescription(), p.featured(), p.placeholder(), related, previous, next);
    }

    private LiveProject read(String snapshot) {
        try {
            return json.readValue(snapshot, LiveProject.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unreadable live project", e);
        }
    }
}
