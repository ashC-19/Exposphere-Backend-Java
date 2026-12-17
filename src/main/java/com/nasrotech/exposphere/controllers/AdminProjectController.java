package com.nasrotech.exposphere.controllers;

import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.models.ContentModels.ActionRequest;
import com.nasrotech.exposphere.models.ContentModels.OrderRequest;
import com.nasrotech.exposphere.models.ContentModels.ProjectInput;
import com.nasrotech.exposphere.service.ProjectService;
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

/** Projects for staff (5.2). STAFF create, edit, submit and return; ADMIN also approve, publish, order and delete. */
@RestController
@RequestMapping("/api/v1/admin/projects")
@Tag(name = "Admin projects", description = "Projects / case studies: editing, approval workflow, order, preview (5.2)")
public class AdminProjectController {

    private final ProjectService service;

    public AdminProjectController(ProjectService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List projects", description = "Manual order; filters status, category, featured, q.")
    public ResponseEntity<BaseResponse> list(@RequestParam(required = false) String status,
            @RequestParam(required = false) String category, @RequestParam(required = false) Boolean featured,
            @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return ResponseBuilder.page(service.list(status, category, featured, q, page, size), "Projects");
    }

    @GetMapping("/{id}")
    @Operation(summary = "One project, with what still stops publishing")
    public ResponseEntity<BaseResponse> get(@PathVariable Long id) {
        return ResponseBuilder.success(List.of(service.get(id)), "Project");
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Create a draft project")
    public ResponseEntity<BaseResponse> create(@RequestBody ProjectInput body) {
        return ResponseBuilder.created(List.of(service.create(body)), "Project created");
    }

    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Save the working copy", description = "Needs the version read; 409 if someone else saved "
            + "first. The project returns to Draft; a live version stays on the website until published again.")
    public ResponseEntity<BaseResponse> update(@PathVariable Long id, @RequestBody ProjectInput body) {
        return ResponseBuilder.success(List.of(service.update(id, body)), "Project saved");
    }

    @PostMapping(path = "/{id}/actions", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Workflow step", description = "SUBMIT, RETURN (STAFF and ADMIN); APPROVE, PUBLISH, UNPUBLISH, "
            + "ARCHIVE, RESTORE (ADMIN).")
    public ResponseEntity<BaseResponse> act(@PathVariable Long id, @RequestBody ActionRequest body) {
        return ResponseBuilder.success(List.of(service.act(id, body.action(), body.version())), "Project updated");
    }

    @PutMapping(path = "/order", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Set the manual order (ADMIN)", description = "ids in their new order; others follow.")
    public ResponseEntity<BaseResponse> reorder(@RequestBody OrderRequest body) {
        service.reorder(body.ids());
        return ResponseBuilder.success(List.of(), "Order saved");
    }

    @PostMapping("/{id}/preview-link")
    @Operation(summary = "A 30-minute preview link for the website")
    public ResponseEntity<BaseResponse> previewLink(@PathVariable Long id) {
        return ResponseBuilder.success(List.of(service.previewLink(id)), "Preview link");
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete an offline project (ADMIN)")
    public ResponseEntity<BaseResponse> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseBuilder.success(List.of(), "Project deleted");
    }
}
