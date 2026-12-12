package com.nasrotech.exposphere.controllers;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.service.HealthService;
import com.nasrotech.exposphere.utils.ResponseBuilder;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/health")
@RequiredArgsConstructor
@Tag(name = "Health", description = "Application health check")
public class HealthController {

    private final HealthService healthService;

    @GetMapping
    @Operation(summary = "Check that the API is running")
    public ResponseEntity<BaseResponse> health() {
        return ResponseBuilder.success(List.of(healthService.currentStatus()), "ExpoSphere API is running");
    }
}
