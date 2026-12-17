package com.nasrotech.exposphere.controllers;

import com.nasrotech.exposphere.models.AssigneeRequest;
import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.models.NoteRequest;
import com.nasrotech.exposphere.models.ResendResult;
import com.nasrotech.exposphere.models.StatusChangeRequest;
import com.nasrotech.exposphere.service.AdminEnquiryService;
import com.nasrotech.exposphere.service.EnquiryNotificationService.Delivery;
import com.nasrotech.exposphere.utils.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Enquiry operations for signed-in staff (4.2). Changes need the CSRF token and the version the user saw. */
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@Tag(name = "Admin: enquiries", description = "List, detail, status, assignment, notes, acknowledgement, deletion")
public class AdminEnquiryController {

    private final AdminEnquiryService service;

    @GetMapping("/enquiries")
    @Operation(summary = "List enquiries", description = "Newest first, 25 per page (max 100). Filters: q (reference, "
            + "name, email, organisation), status, type, service, assignee (user id or 'none'), from / to (dates, "
            + "India time), since (ISO moment, strictly after), sort (newest | oldest), page. Paging in X-Total-Elements, X-Total-Pages, X-Page, X-Size.")
    public ResponseEntity<BaseResponse> list(@Parameter(hidden = true) @RequestParam Map<String, String> filters) {
        return ResponseBuilder.page(service.list(filters), "Enquiries");
    }

    @GetMapping("/enquiries/{reference}")
    @Operation(summary = "One enquiry with its history and notes")
    @ApiResponse(responseCode = "404", description = "RES_404: no enquiry with this reference")
    public ResponseEntity<BaseResponse> detail(@PathVariable String reference) {
        return ResponseBuilder.success(List.of(service.detail(reference)), "Enquiry");
    }

    @PatchMapping(path = "/enquiries/{reference}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Change the status", description = "Only the moves in allowedNextStatuses. Optional reason "
            + "(up to 300 characters) when closing.")
    @ApiResponse(responseCode = "400", description = "BUS_400: move not allowed; VAL_001: bad request")
    @ApiResponse(responseCode = "409", description = "RES_412: changed by someone else since it was loaded")
    public ResponseEntity<BaseResponse> status(@PathVariable String reference,
            @RequestBody StatusChangeRequest body) {
        return ResponseBuilder.success(List.of(service.changeStatus(reference, body)), "Status changed");
    }

    @PutMapping(path = "/enquiries/{reference}/assignee", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Assign to an active user, or unassign (userId null)")
    public ResponseEntity<BaseResponse> assign(@PathVariable String reference, @RequestBody AssigneeRequest body) {
        return ResponseBuilder.success(List.of(service.assign(reference, body)), "Assignment saved");
    }

    @PostMapping(path = "/enquiries/{reference}/notes", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Add an internal note", description = "Up to 2,000 characters. Never shown to the visitor.")
    public ResponseEntity<BaseResponse> addNote(@PathVariable String reference, @RequestBody NoteRequest body) {
        return ResponseBuilder.created(List.of(service.addNote(reference, body)), "Note added");
    }

    @PostMapping("/enquiries/{reference}/resend-acknowledgement")
    @Operation(summary = "Send the acknowledgement email again")
    public ResponseEntity<BaseResponse> resend(@PathVariable String reference) {
        Delivery delivery = service.resendAcknowledgement(reference);
        String message = switch (delivery) {
            case SENT -> "Acknowledgement sent again.";
            case DEVELOPMENT_MODE -> "Email is in development mode: the acknowledgement was written to the log, "
                    + "not sent.";
            case FAILED -> "The acknowledgement could not be sent. Try again later.";
        };
        return ResponseBuilder.success(List.of(new ResendResult(delivery == Delivery.SENT)), message);
    }

    @DeleteMapping("/enquiries/{reference}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete an enquiry (ADMIN)", description = "Permanent, with its history and notes. "
            + "confirm must repeat the reference.")
    public ResponseEntity<BaseResponse> delete(@PathVariable String reference,
            @RequestParam(name = "confirm", required = false) String confirm) {
        service.delete(reference, confirm);
        return ResponseBuilder.success(List.of(), "Enquiry deleted");
    }

    @GetMapping("/assignees")
    @Operation(summary = "Active users who can be assigned (id and name)")
    public ResponseEntity<BaseResponse> assignees() {
        return ResponseBuilder.success(service.assignees(), "Assignees");
    }
}
