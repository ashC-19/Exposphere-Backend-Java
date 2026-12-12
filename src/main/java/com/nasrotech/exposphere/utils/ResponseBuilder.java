package com.nasrotech.exposphere.utils;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.models.BaseResponse;

/** The single place where BaseResponse envelopes are created. */
public final class ResponseBuilder {

    public static final String HDR_TOTAL_ELEMENTS = "X-Total-Elements";
    public static final String HDR_TOTAL_PAGES = "X-Total-Pages";
    public static final String HDR_PAGE = "X-Page";
    public static final String HDR_SIZE = "X-Size";

    private ResponseBuilder() {}

    public static ResponseEntity<BaseResponse> success(List<? extends Object> body, String message) {
        return ResponseEntity.ok(envelope(HttpStatus.OK, body, message));
    }

    public static ResponseEntity<BaseResponse> created(List<? extends Object> body, String message) {
        return ResponseEntity.status(HttpStatus.CREATED).body(envelope(HttpStatus.CREATED, body, message));
    }

    /** A payload with a non-2xx status that is not an error item, e.g. 503 from the health check. */
    public static ResponseEntity<BaseResponse> withStatus(HttpStatus status, List<? extends Object> body, String message) {
        return ResponseEntity.status(status).body(envelope(status, body, message));
    }

    /** A page of results: content in the body, paging details in the X-* headers. */
    public static ResponseEntity<BaseResponse> page(Page<?> page, String message) {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HDR_TOTAL_ELEMENTS, String.valueOf(page.getTotalElements()));
        headers.add(HDR_TOTAL_PAGES, String.valueOf(page.getTotalPages()));
        headers.add(HDR_PAGE, String.valueOf(page.getNumber()));
        headers.add(HDR_SIZE, String.valueOf(page.getSize()));
        return ResponseEntity.ok().headers(headers).body(envelope(HttpStatus.OK, page.getContent(), message));
    }

    public static ResponseEntity<BaseResponse> error(
            HttpStatus status,
            String message,
            List<Map<String, Object>> errors) {
        BaseResponse resp = new BaseResponse(String.valueOf(status.value()), Collections.emptyList(), errors, message);
        return ResponseEntity.status(status).body(resp);
    }

    public static Map<String, Object> errorItem(
            ErrorCode code,
            String message,
            String field,
            Object rejectedValue,
            String correlationId,
            String path) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code.getCode());
        m.put("message", message);
        if (field != null) m.put("field", field);
        if (rejectedValue != null) m.put("rejectedValue", rejectedValue);
        m.put("timestamp", OffsetDateTime.now().toString());
        if (correlationId != null) m.put("correlationId", correlationId);
        if (path != null) m.put("path", path);
        return m;
    }

    private static BaseResponse envelope(HttpStatus status, List<? extends Object> body, String message) {
        return new BaseResponse(String.valueOf(status.value()), body, Collections.emptyList(), message);
    }
}
