package com.nasrotech.exposphere.controllers;

import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.models.EnquiryRequest;
import com.nasrotech.exposphere.models.EnquirySubmission;
import com.nasrotech.exposphere.service.EnquiryService;
import com.nasrotech.exposphere.utils.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/enquiries")
@RequiredArgsConstructor
@Tag(name = "Enquiries", description = "Enquiries from the website's Contact form")
public class EnquiryController {

    private final EnquiryService enquiryService;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Send an enquiry",
            description = "Validates and stores an enquiry and returns its reference. Sending the same idempotencyKey "
                    + "again returns the original reference (200, duplicate: true). Body at most 16 KB.")
    @ApiResponse(responseCode = "201", description = "Stored; respBody[0] = {reference, duplicate: false}")
    @ApiResponse(responseCode = "200", description = "Already received; respBody[0] = {reference, duplicate: true}")
    @ApiResponse(responseCode = "400", description = "VAL_001 per invalid field (field + message), REQ_001 for "
            + "malformed JSON or an unknown property, ENQ_400 when sent too quickly (send again)")
    @ApiResponse(responseCode = "413", description = "REQ_413: request body larger than 16 KB")
    @ApiResponse(responseCode = "415", description = "REQ_004: not application/json")
    @ApiResponse(responseCode = "429", description = "REQ_429: too many enquiries from this address (5 per 10 minutes, "
            + "20 per day); Retry-After gives the wait in seconds")
    @ApiResponse(responseCode = "503", description = "ENQ_503: online enquiries switched off; GEN_503: database "
            + "unavailable")
    public ResponseEntity<BaseResponse> submit(@RequestBody EnquiryRequest request, HttpServletRequest http) {
        // The direct connection address only (R-5): X-Forwarded-For is trusted only behind a configured proxy (Phase 7).
        EnquirySubmission result = enquiryService.submit(request, http.getRemoteAddr());
        if (result.duplicate()) {
            return ResponseBuilder.success(List.of(result), "Enquiry already received");
        }
        return ResponseBuilder.created(List.of(result), "Enquiry received");
    }
}
