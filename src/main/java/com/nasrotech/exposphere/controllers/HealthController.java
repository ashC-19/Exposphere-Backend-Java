package com.nasrotech.exposphere.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.models.HealthStatus;
import com.nasrotech.exposphere.service.HealthService;
import com.nasrotech.exposphere.utils.ResponseBuilder;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/health")
@RequiredArgsConstructor
@Tag(name = "Health", description = "Application health check")
public class HealthController {

    private final HealthService healthService;

    @GetMapping
    @Operation(summary = "Check that the API and its database are available")
    @ApiResponse(responseCode = "200", description = "API and database are up")
    @ApiResponse(responseCode = "503", description = "API is running but the database is unavailable")
    public ResponseEntity<BaseResponse> health() {
        HealthStatus health = healthService.currentStatus();
        if (health.isUp()) {
            return ResponseBuilder.success(List.of(health), "ExpoSphere API is running");
        }
        return ResponseBuilder.withStatus(HttpStatus.SERVICE_UNAVAILABLE, List.of(health),
                "ExpoSphere API is running but the database is unavailable");
    }
}
