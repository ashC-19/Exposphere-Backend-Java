package com.nasrotech.exposphere.controllers;

import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.service.PublicContentService;
import com.nasrotech.exposphere.utils.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What the website reads (5.2): published projects and gallery images, counts, and draft previews. No sign-in. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Content", description = "Published projects and gallery for the website (5.2)")
public class PublicContentController {

    private static final String CACHE = "public, max-age=300";

    private final PublicContentService service;

    public PublicContentController(PublicContentService service) {
        this.service = service;
    }

    @GetMapping("/projects")
    @Operation(summary = "Published projects", description = "Manual order, card fields; optional category, featured, "
            + "service (category or related service).")
    public ResponseEntity<BaseResponse> projects(@RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean featured, @RequestParam(required = false) String service,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "100") int size) {
        return cached(ResponseBuilder.page(this.service.projects(category, featured, service, page, size), "Projects"));
    }

    @GetMapping("/projects/{slug}")
    @Operation(summary = "One published case study", description = "With related projects and previous / next.")
    public ResponseEntity<BaseResponse> project(@PathVariable String slug) {
        return cached(ResponseBuilder.success(List.of(service.project(slug)), "Project"));
    }

    @GetMapping("/gallery")
    @Operation(summary = "Published gallery images", description = "Manual order; optional category, featured.")
    public ResponseEntity<BaseResponse> gallery(@RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean featured, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return cached(ResponseBuilder.page(service.gallery(category, featured, page, size), "Gallery"));
    }

    @GetMapping("/content/summary")
    @Operation(summary = "Counts of published projects and gallery images", description = "For the navigation "
            + "thresholds (Our Work from 3 projects, Gallery from 12 images).")
    public ResponseEntity<BaseResponse> summary() {
        return cached(ResponseBuilder.success(List.of(service.summary()), "Content summary"));
    }

    @GetMapping("/preview/projects/{slug}")
    @Operation(summary = "A draft project for a valid preview link", description = "Never cached or indexed; 404 for "
            + "an expired, altered or other-project token.")
    public ResponseEntity<BaseResponse> preview(@PathVariable String slug, @RequestParam(required = false) String token) {
        ResponseEntity<BaseResponse> response = ResponseBuilder.success(List.of(service.preview(slug, token)), "Preview");
        return ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Robots-Tag", "noindex, nofollow")
                .body(response.getBody());
    }

    private static ResponseEntity<BaseResponse> cached(ResponseEntity<BaseResponse> response) {
        return ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders())
                .header(HttpHeaders.CACHE_CONTROL, CACHE)
                .body(response.getBody());
    }
}
