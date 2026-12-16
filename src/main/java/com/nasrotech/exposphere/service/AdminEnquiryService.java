package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.models.AdminEnquiryDetail;
import com.nasrotech.exposphere.models.AdminEnquirySummary;
import com.nasrotech.exposphere.models.AssigneeRef;
import com.nasrotech.exposphere.models.AssigneeRequest;
import com.nasrotech.exposphere.models.NoteRequest;
import com.nasrotech.exposphere.models.StatusChangeRequest;
import com.nasrotech.exposphere.service.EnquiryNotificationService.Delivery;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;

/** Admin enquiry operations (4.2). Callers are signed-in staff; deletion is ADMIN only (checked in the controller). */
public interface AdminEnquiryService {

    /** Filters as received from the request (strings), validated here: q, status, type, service, assignee, from, to, sort, page, size. */
    Page<AdminEnquirySummary> list(Map<String, String> filters);

    AdminEnquiryDetail detail(String reference);

    AdminEnquiryDetail changeStatus(String reference, StatusChangeRequest request);

    AdminEnquiryDetail assign(String reference, AssigneeRequest request);

    AdminEnquiryDetail addNote(String reference, NoteRequest request);

    Delivery resendAcknowledgement(String reference);

    void delete(String reference, String confirmation);

    List<AssigneeRef> assignees();
}
