package com.nasrotech.exposphere.controllers;

import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.models.ContentModels.ActionRequest;
import com.nasrotech.exposphere.models.ContentModels.GalleryInput;
import com.nasrotech.exposphere.models.ContentModels.OrderRequest;
import com.nasrotech.exposphere.service.GalleryService;
import com.nasrotech.exposphere.utils.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Gallery images for staff (5.2), with the same workflow as projects. */
@RestController
@RequestMapping("/api/v1/admin/gallery")
@Tag(name = "Admin gallery", description = "Gallery images: editing, approval workflow, order (5.2)")
public class AdminGalleryController {

    private final GalleryService service;

    public AdminGalleryController(GalleryService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List gallery images", description = "Manual order; filters status, category, featured.")
    public ResponseEntity<BaseResponse> list(@RequestParam(required = false) String status,
            @RequestParam(required = false) String category, @RequestParam(required = false) Boolean featured,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "100") int size) {
        return ResponseBuilder.page(service.list(status, category, featured, page, size), "Gallery");
    }

    @GetMapping("/{id}")
    @Operation(summary = "One gallery image")
    public ResponseEntity<BaseResponse> get(@PathVariable Long id) {
        return ResponseBuilder.success(List.of(service.get(id)), "Gallery image");
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Add a library image to the gallery (Draft)")
    public ResponseEntity<BaseResponse> create(@RequestBody GalleryInput body) {
        return ResponseBuilder.created(List.of(service.create(body)), "Gallery image added");
    }

    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Change an offline gallery image", description = "Needs the version read; 409 on conflict.")
    public ResponseEntity<BaseResponse> update(@PathVariable Long id, @RequestBody GalleryInput body) {
        return ResponseBuilder.success(List.of(service.update(id, body)), "Gallery image saved");
    }

    @PostMapping(path = "/{id}/actions", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Workflow step", description = "As for projects.")
    public ResponseEntity<BaseResponse> act(@PathVariable Long id, @RequestBody ActionRequest body) {
        return ResponseBuilder.success(List.of(service.act(id, body.action(), body.version())), "Gallery image updated");
    }

    @PutMapping(path = "/order", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Set the manual order (ADMIN)")
    public ResponseEntity<BaseResponse> reorder(@RequestBody OrderRequest body) {
        service.reorder(body.ids());
        return ResponseBuilder.success(List.of(), "Order saved");
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Remove an offline image from the gallery (ADMIN)", description = "The library file stays.")
    public ResponseEntity<BaseResponse> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseBuilder.success(List.of(), "Gallery image removed");
    }
}
