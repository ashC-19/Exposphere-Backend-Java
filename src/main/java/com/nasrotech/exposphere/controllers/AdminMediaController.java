package com.nasrotech.exposphere.controllers;

import com.nasrotech.exposphere.exceptions.FieldValidationException;
import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.models.MediaAssetUpdate;
import com.nasrotech.exposphere.service.MediaService;
import com.nasrotech.exposphere.utils.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Media library for staff (5.1). ADMIN and STAFF; changes need the CSRF token. */
@RestController
@RequestMapping("/api/v1/admin/media")
@Tag(name = "Admin media", description = "Media library: upload, list, edit, delete (5.1)")
public class AdminMediaController {

    private final MediaService service;

    public AdminMediaController(MediaService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload an image", description = "JPEG, PNG or WebP (checked by content), up to 20 MB, "
            + "1,200–8,000 pixels on the longer side. Camera and location data are removed.")
    public ResponseEntity<BaseResponse> upload(@RequestPart(name = "file", required = false) MultipartFile file)
            throws IOException {
        if (file == null || file.isEmpty()) {
            throw FieldValidationException.of("file", "Choose an image to upload.");
        }
        return ResponseBuilder.created(List.of(service.upload(file.getBytes(), file.getOriginalFilename())),
                "Image uploaded");
    }

    @GetMapping
    @Operation(summary = "List the library", description = "Newest first; q searches name, alt text and caption.")
    public ResponseEntity<BaseResponse> list(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "24") int size) {
        return ResponseBuilder.page(service.list(q, page, size), "Media");
    }

    @GetMapping("/{id}")
    @Operation(summary = "One image's details")
    public ResponseEntity<BaseResponse> get(@PathVariable Long id) {
        return ResponseBuilder.success(List.of(service.get(id)), "Image");
    }

    @PatchMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Edit alt text, caption, credit and the stock flag")
    public ResponseEntity<BaseResponse> update(@PathVariable Long id, @RequestBody MediaAssetUpdate body) {
        return ResponseBuilder.success(List.of(service.update(id, body)), "Image updated");
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete an unused image", description = "409 when a project or gallery item uses it.")
    public ResponseEntity<BaseResponse> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseBuilder.success(List.of(), "Image deleted");
    }
}
