package com.nasrotech.exposphere.controllers;

import com.nasrotech.exposphere.models.AdminUserCreate;
import com.nasrotech.exposphere.models.AdminUserUpdate;
import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.security.AdminPrincipal;
import com.nasrotech.exposphere.service.AdminUserService;
import com.nasrotech.exposphere.utils.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Staff accounts (4.2, Q-4.1-4): ADMIN only. Temporary passwords appear once in the answer and nowhere else. */
@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin: users", description = "Add, change, disable and reset staff accounts (ADMIN only)")
public class AdminUserController {

    private final AdminUserService service;

    @GetMapping
    @Operation(summary = "All accounts")
    public ResponseEntity<BaseResponse> list() {
        return ResponseBuilder.success(service.list(), "Users");
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Add an account", description = "Returns {user, temporaryPassword}; the password is shown "
            + "once and must be changed at the first sign-in.")
    public ResponseEntity<BaseResponse> create(@RequestBody AdminUserCreate body) {
        return ResponseBuilder.created(List.of(service.create(body)), "User created");
    }

    @PatchMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Change name, role or enabled", description = "You cannot disable or demote yourself; at "
            + "least one active ADMIN remains.")
    public ResponseEntity<BaseResponse> update(@AuthenticationPrincipal AdminPrincipal principal,
            @PathVariable Long id, @RequestBody AdminUserUpdate body) {
        return ResponseBuilder.success(List.of(service.update(principal.id(), id, body)), "User updated");
    }

    @PostMapping("/{id}/reset-password")
    @Operation(summary = "Issue a new temporary password", description = "Also unlocks the account.")
    public ResponseEntity<BaseResponse> resetPassword(@AuthenticationPrincipal AdminPrincipal principal,
            @PathVariable Long id) {
        return ResponseBuilder.success(List.of(service.resetPassword(principal.id(), id)), "Temporary password issued");
    }
}
