package com.nasrotech.exposphere.support;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Test data for Phase 5 content: media rows (no files unless a test stores one) and request bodies. */
public final class ContentTestData {

    private ContentTestData() {}

    public static long asset(JdbcTemplate jdbc, String altText) {
        return asset(jdbc, altText, false);
    }

    public static long asset(JdbcTemplate jdbc, String altText, boolean stock) {
        return jdbc.queryForObject("INSERT INTO media_assets (file_key, content_type, bytes, width, height, alt_text, "
                + "is_stock) VALUES (?, 'image/jpeg', 1000, 1600, 900, ?, ?) RETURNING id", Long.class,
                UUID.randomUUID().toString().replace("-", "") + ".jpg", altText, stock);
    }

    public static String keyOf(JdbcTemplate jdbc, long asset) {
        return jdbc.queryForObject("SELECT file_key FROM media_assets WHERE id = ?", String.class, asset);
    }

    /** A complete, publishable project body (every rule met) for the given cover image. */
    public static Map<String, Object> project(String slug, long cover) {
        Map<String, Object> body = new HashMap<>();
        body.put("title", "Sample Launch " + slug);
        body.put("slug", slug);
        body.put("category", "corporate-events");
        body.put("shortDescription", "A fictional sample project for tests.");
        body.put("overview", "First paragraph.\n\n- a point\n- another point");
        body.put("challenge", "The challenge.");
        body.put("coverAssetId", cover);
        body.put("services", List.of("brand-activations"));
        body.put("images", new ArrayList<>(List.of(Map.of("assetId", cover, "caption", "Stage"))));
        body.put("relatedProjectIds", List.of());
        body.put("permission", Map.of("givenBy", "Sample Client Co.", "date", "2026-12-01", "method", "EMAIL",
                "note", "Approved by email"));
        body.put("featured", false);
        return body;
    }

    public static Map<String, Object> galleryItem(long asset) {
        Map<String, Object> body = new HashMap<>();
        body.put("assetId", asset);
        body.put("category", "luxury-weddings");
        body.put("featured", false);
        body.put("permission", Map.of("givenBy", "Sample Client Co.", "date", "2026-12-01", "method", "WRITTEN"));
        return body;
    }
}
