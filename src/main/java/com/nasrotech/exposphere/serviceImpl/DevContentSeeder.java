package com.nasrotech.exposphere.serviceImpl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.entities.GalleryItem;
import com.nasrotech.exposphere.entities.MediaAsset;
import com.nasrotech.exposphere.entities.Project;
import com.nasrotech.exposphere.enums.ContentStatus;
import com.nasrotech.exposphere.models.ContentModels.ImageInput;
import com.nasrotech.exposphere.repositories.GalleryItemRepository;
import com.nasrotech.exposphere.repositories.MediaAssetRepository;
import com.nasrotech.exposphere.repositories.ProjectRepository;
import com.nasrotech.exposphere.service.MediaStorage;
import com.nasrotech.exposphere.utils.ImageProcessor;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The development seed (Q-5.0-4, TC-5.2-12): fictional placeholder projects and gallery images from
 * {@code dev-seed/seed-content.json}, using free-licence stock photos. Every record and image is marked placeholder
 * (and stock), so production never shows them and the publish rules would refuse them there. Runs only on a
 * database named in {@code app.content.seed-databases} (default {@code exposphere}).
 */
@Component
public class DevContentSeeder {

    public static final String NAME = "seed-dev-content";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final AppProperties props;
    private final MediaAssetRepository assets;
    private final ProjectRepository projects;
    private final GalleryItemRepository gallery;
    private final ProjectServiceImpl projectService;
    private final MediaStorage storage;

    public DevContentSeeder(JdbcTemplate jdbc, ObjectMapper json, AppProperties props, MediaAssetRepository assets,
            ProjectRepository projects, GalleryItemRepository gallery, ProjectServiceImpl projectService,
            MediaStorage storage) {
        this.jdbc = jdbc;
        this.json = json;
        this.props = props;
        this.assets = assets;
        this.projects = projects;
        this.gallery = gallery;
        this.projectService = projectService;
        this.storage = storage;
    }

    /** The command: {@code seed-dev-content [folder]} or {@code seed-dev-content --remove}. */
    public int run(String[] args, PrintStream out) {
        try {
            if (List.of(args).contains("--remove")) {
                out.println(remove() + " placeholder records removed.");
                return 0;
            }
            Path folder = Path.of(args.length > 1 && !args[1].startsWith("--") ? args[1] : "dev-seed");
            out.println(seed(folder));
            return 0;
        } catch (IllegalStateException | IOException e) {
            out.println("Not seeded: " + e.getMessage());
            return 1;
        }
    }

    private void checkDatabase() {
        String database = jdbc.queryForObject("SELECT current_database()", String.class);
        if (!props.getContent().getSeedDatabases().contains(database)) {
            throw new IllegalStateException("Refusing to seed " + database
                    + ": the seed writes only to the development database (" + String.join(", ",
                    props.getContent().getSeedDatabases()) + ").");
        }
    }

    @Transactional
    public String seed(Path folder) throws IOException {
        checkDatabase();
        Integer existing = jdbc.queryForObject("SELECT count(*) FROM projects WHERE placeholder", Integer.class);
        if (existing != null && existing > 0) {
            return "Already seeded (" + existing + " placeholder projects). Use --remove first to seed again.";
        }
        JsonNode content = json.readTree(folder.resolve("seed-content.json").toFile());
        AppProperties.Media media = props.getMedia();
        ImageProcessor processor = new ImageProcessor(media.getMaxBytes(), media.getMaxSide(), media.getMinLongSide());
        Map<String, Long> images = new HashMap<>();
        List<String> savedKeys = new ArrayList<>();
        try {
            for (JsonNode image : content.path("images")) {
                ImageProcessor.Result result = processor.process(Files.readAllBytes(folder.resolve("images")
                        .resolve(image.path("file").asText()).normalize()));
                String key = UUID.randomUUID().toString().replace("-", "") + "." + result.extension();
                storage.save(key, result.bytes());
                savedKeys.add(key);
                MediaAsset asset = new MediaAsset();
                asset.setFileKey(key);
                asset.setOriginalName(image.path("file").asText());
                asset.setContentType(result.contentType());
                asset.setBytes(result.bytes().length);
                asset.setWidth(result.width());
                asset.setHeight(result.height());
                asset.setAltText(image.path("alt").asText());
                asset.setCaption(text(image, "caption"));
                asset.setCredit(text(image, "credit"));
                asset.setStock(true);
                asset.setPlaceholder(true);
                asset.setCreatedBy(NAME);
                images.put(image.path("key").asText(), assets.save(asset).getId());
            }
            Map<String, Project> bySlug = new HashMap<>();
            int position = 1000;
            for (JsonNode node : content.path("projects")) {
                Project p = new Project();
                p.setTitle(node.path("title").asText());
                p.setSlug(node.path("slug").asText());
                p.setCategory(node.path("category").asText());
                p.setShortDescription(node.path("shortDescription").asText());
                p.setOverview(text(node, "overview"));
                p.setChallenge(text(node, "challenge"));
                p.setApproach(text(node, "approach"));
                p.setExecution(text(node, "execution"));
                p.setOutcome(text(node, "outcome"));
                p.setClientName(text(node, "clientName"));
                p.setLocation(text(node, "location"));
                p.setEventDate(node.hasNonNull("eventDate") ? LocalDate.parse(node.path("eventDate").asText()) : null);
                p.setFeatured(node.path("featured").asBoolean());
                p.setCoverAssetId(images.get(node.path("cover").asText()));
                p.setPosition(position++);
                p.setPlaceholder(true);
                p.setStatus(ContentStatus.PUBLISHED);
                p.setPublishedAt(Instant.now());
                p.setCreatedBy(NAME);
                bySlug.put(p.getSlug(), projects.saveAndFlush(p));
            }
            for (JsonNode node : content.path("projects")) {
                Project p = bySlug.get(node.path("slug").asText());
                List<String> services = new ArrayList<>();
                node.path("services").forEach(s -> services.add(s.asText()));
                List<ImageInput> projectImages = new ArrayList<>();
                node.path("images").forEach(i -> projectImages.add(new ImageInput(images.get(i.path("image").asText()),
                        text(i, "caption"))));
                List<Long> related = new ArrayList<>();
                node.path("related").forEach(r -> related.add(bySlug.get(r.asText()).getId()));
                projectService.writeChildren(p.getId(), new ProjectServiceImpl.Children(services, projectImages, related));
            }
            for (Project p : bySlug.values()) {
                projectService.makeLive(p);
                projects.saveAndFlush(p);
            }
            int galleryPosition = 1000;
            for (JsonNode node : content.path("gallery")) {
                GalleryItem item = new GalleryItem();
                item.setAssetId(images.get(node.path("image").asText()));
                item.setCategory(text(node, "category"));
                item.setProjectId(node.hasNonNull("project") ? bySlug.get(node.path("project").asText()).getId() : null);
                item.setFeatured(node.path("featured").asBoolean());
                item.setPosition(galleryPosition++);
                item.setPlaceholder(true);
                item.setStatus(ContentStatus.PUBLISHED);
                item.setPublishedAt(Instant.now());
                item.setCreatedBy(NAME);
                gallery.saveAndFlush(item);
            }
            return "Seeded " + images.size() + " placeholder images, " + bySlug.size() + " projects and "
                    + content.path("gallery").size() + " gallery images (shown only with CONTENT_SHOW_PLACEHOLDERS=true).";
        } catch (RuntimeException | IOException e) {
            savedKeys.forEach(storage::delete);
            throw e;
        }
    }

    /**
     * Hosted demo without a persistent disk (Render free plan): makes sure the sample content is complete after a
     * restart. An empty database is seeded; otherwise every sample photo whose file is missing is re-created from the
     * seed folder under its existing key, so rows, pages and image addresses stay valid. Uploaded files are never
     * touched; a sample row whose name points outside the seed folder is skipped.
     */
    @Transactional
    public String ensureSampleContent(Path folder) throws IOException {
        checkDatabase();
        Integer existing = jdbc.queryForObject("SELECT count(*) FROM projects WHERE placeholder", Integer.class);
        if (existing == null || existing == 0) {
            return seed(folder);
        }
        Path imagesFolder = folder.resolve("images").toAbsolutePath().normalize();
        Path preparedFolder = folder.resolve("processed").toAbsolutePath().normalize();
        AppProperties.Media media = props.getMedia();
        ImageProcessor processor = new ImageProcessor(media.getMaxBytes(), media.getMaxSide(), media.getMinLongSide());
        int restored = 0;
        int failed = 0;
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT file_key, original_name FROM media_assets WHERE placeholder AND created_by = ?", NAME)) {
            String key = (String) row.get("file_key");
            if (storage.read(key).isPresent()) {
                continue;
            }
            String name = String.valueOf(row.get("original_name"));
            Path source = imagesFolder.resolve(name).normalize();
            Path prepared = preparedFolder.resolve(name).normalize();
            if (!source.startsWith(imagesFolder) || !prepared.startsWith(preparedFolder)) {
                failed++;
                continue;
            }
            try {
                if (Files.isRegularFile(prepared)) {
                    storage.save(key, Files.readAllBytes(prepared)); // prepared while the image was built
                } else if (Files.isRegularFile(source)) {
                    storage.save(key, processor.process(Files.readAllBytes(source)).bytes());
                } else {
                    failed++;
                    continue;
                }
                restored++;
            } catch (RuntimeException | IOException e) {
                failed++;
            }
        }
        return "Sample content present: " + restored + " missing sample photos restored"
                + (failed > 0 ? ", " + failed + " could not be restored." : ".");
    }

    /** Removes every placeholder project, gallery image and media file (before real content arrives). */
    @Transactional
    public int remove() {
        checkDatabase();
        List<String> keys = jdbc.queryForList("SELECT file_key FROM media_assets WHERE placeholder", String.class);
        int count = jdbc.update("DELETE FROM gallery_items WHERE placeholder");
        count += jdbc.update("DELETE FROM projects WHERE placeholder");
        count += jdbc.update("""
                DELETE FROM media_assets a WHERE placeholder
                  AND NOT EXISTS (SELECT 1 FROM projects p WHERE p.cover_asset_id = a.id)
                  AND NOT EXISTS (SELECT 1 FROM project_images i WHERE i.asset_id = a.id)
                  AND NOT EXISTS (SELECT 1 FROM gallery_items g WHERE g.asset_id = a.id)
                """);
        List<String> left = jdbc.queryForList("SELECT file_key FROM media_assets WHERE placeholder", String.class);
        List<String> gone = keys.stream().filter(k -> !left.contains(k)).toList();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                gone.forEach(storage::delete); // files go only once the rows are really gone
            }
        });
        return count;
    }

    private static String text(JsonNode node, String field) {
        return node.hasNonNull(field) && !node.path(field).asText().isBlank() ? node.path(field).asText() : null;
    }
}
