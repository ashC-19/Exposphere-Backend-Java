package com.nasrotech.exposphere.controllers;

import com.nasrotech.exposphere.security.AdminPrincipal;
import com.nasrotech.exposphere.service.MediaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Serves media files (5.1). Images used by published content are public and cacheable; any other image only to
 * signed-in staff, never cached (Q-5.1-3). Everything else, including malformed keys, is a plain 404.
 */
@RestController
@Tag(name = "Media", description = "Image files")
public class MediaController {

    private final MediaService service;

    public MediaController(MediaService service) {
        this.service = service;
    }

    @GetMapping("/media/{key}")
    @Operation(summary = "An image file")
    public ResponseEntity<byte[]> file(@PathVariable String key,
            @RequestParam(name = "preview", required = false) String preview) {
        return service.serve(key, signedInStaff(), preview)
                .map(file -> ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_TYPE, file.contentType())
                        .header("X-Content-Type-Options", "nosniff")
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        // A week, not "immutable": an image taken off the site stops being cached within days.
                        .header(HttpHeaders.CACHE_CONTROL, file.isPublic() ? "public, max-age=604800" : "private, no-store")
                        .body(file.bytes()))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    private static boolean signedInStaff() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof AdminPrincipal principal && !principal.mustChangePassword();
    }
}
