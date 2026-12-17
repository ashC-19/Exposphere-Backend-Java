package com.nasrotech.exposphere.repositories;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** TC-5.1-01: the V5 content tables and the rules the database itself enforces. Rolls back. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ContentSchemaTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private javax.sql.DataSource dataSource;
    private long asset;

    /** Runs a statement that must fail inside a savepoint, so the test's transaction carries on afterwards. */
    private org.assertj.core.api.AbstractThrowableAssert<?, ? extends Throwable> refused(Runnable statement) {
        java.sql.Connection connection = org.springframework.jdbc.datasource.DataSourceUtils.getConnection(dataSource);
        return assertThatThrownBy(() -> {
            java.sql.Savepoint savepoint = connection.setSavepoint();
            try {
                statement.run();
            } finally {
                connection.rollback(savepoint);
            }
        });
    }

    @BeforeEach
    void setUp() {
        asset = jdbc.queryForObject("INSERT INTO media_assets (file_key, content_type, bytes, width, height) "
                + "VALUES ('0123456789abcdef0123456789abcdef.jpg', 'image/jpeg', 10, 1600, 900) RETURNING id", Long.class);
    }

    private long project(String slug) {
        return jdbc.queryForObject("INSERT INTO projects (title, slug, category, short_description) "
                + "VALUES ('T', ?, 'corporate-events', 'S') RETURNING id", Long.class, slug);
    }

    @Test
    void newRecordsStartAsUnpublishedDrafts() {
        long id = project("first-project");
        assertThat(jdbc.queryForMap("SELECT status, featured, placeholder, position, version FROM projects WHERE id = ?", id))
                .containsEntry("status", "DRAFT").containsEntry("featured", false).containsEntry("placeholder", false)
                .containsEntry("position", 0).containsEntry("version", 0L);
    }

    @Test
    void slugsAreUniqueAndWellFormed() {
        project("same-slug");
        refused(() -> project("same-slug")).isInstanceOf(DataIntegrityViolationException.class);
        refused(() -> project("Not A Slug")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void statusCategoryAndContentTypeAreChecked() {
        refused(() -> jdbc.update("INSERT INTO projects (title, slug, category, short_description, status) "
                + "VALUES ('T', 'a', 'corporate-events', 'S', 'LIVE')")).isInstanceOf(DataIntegrityViolationException.class);
        project("b"); // a valid category and status
        refused(() -> jdbc.update("INSERT INTO projects (title, slug, category, short_description) "
                + "VALUES ('T', 'c', 'space-launches', 'S')")).isInstanceOf(DataIntegrityViolationException.class);
        refused(() -> jdbc.update("INSERT INTO media_assets (file_key, content_type, bytes, width, height) "
                + "VALUES ('k.svg', 'image/svg+xml', 1, 1, 1)")).isInstanceOf(DataIntegrityViolationException.class);
        refused(() -> jdbc.update("INSERT INTO gallery_items (asset_id, category) VALUES (?, 'space')", asset))
                .isInstanceOf(DataIntegrityViolationException.class);
        refused(() -> jdbc.update("INSERT INTO project_services (project_id, service_slug) VALUES (?, 'space')",
                project("d"))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void imagesInUseCannotBeRemovedAndProjectsTakeTheirLinksWithThem() {
        long id = project("with-images");
        jdbc.update("UPDATE projects SET cover_asset_id = ? WHERE id = ?", asset, id);
        jdbc.update("INSERT INTO project_images (project_id, asset_id, position) VALUES (?, ?, 0)", id, asset);
        jdbc.update("INSERT INTO project_services (project_id, service_slug) VALUES (?, 'brand-activations')", id);
        long other = project("other");
        jdbc.update("INSERT INTO project_related (project_id, related_project_id, position) VALUES (?, ?, 0)", id, other);
        refused(() -> jdbc.update("INSERT INTO project_related (project_id, related_project_id, position) "
                + "VALUES (?, ?, 1)", id, id)).isInstanceOf(DataIntegrityViolationException.class);

        refused(() -> jdbc.update("DELETE FROM media_assets WHERE id = ?", asset))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("DELETE FROM projects WHERE id = ?", other);
        jdbc.update("DELETE FROM projects WHERE id = ?", id);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM project_images", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM project_services", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM project_related", Integer.class)).isZero();
    }

    @Test
    void galleryItemsMayLinkAProjectAndLoseTheLinkWhenItGoes() {
        long id = project("linked");
        long item = jdbc.queryForObject("INSERT INTO gallery_items (asset_id, project_id) VALUES (?, ?) RETURNING id",
                Long.class, asset, id);
        jdbc.update("DELETE FROM projects WHERE id = ?", id);
        assertThat(jdbc.queryForObject("SELECT project_id FROM gallery_items WHERE id = ?", Long.class, item)).isNull();
    }
}
