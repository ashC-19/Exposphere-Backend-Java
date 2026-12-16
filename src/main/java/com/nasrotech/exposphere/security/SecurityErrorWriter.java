package com.nasrotech.exposphere.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.config.CorrelationIdFilter;
import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.utils.ResponseBuilder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

/** Writes the usual BaseResponse envelope from inside the security filters, where controller advice cannot. */
public class SecurityErrorWriter {

    private final ObjectMapper json;

    public SecurityErrorWriter(ObjectMapper json) {
        this.json = json;
    }

    public void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, ErrorCode code,
            String message) throws IOException {
        var body = ResponseBuilder.error(status, status.getReasonPhrase(), List.of(ResponseBuilder.errorItem(code,
                message, null, null, CorrelationIdFilter.currentId(), request.getRequestURI()))).getBody();
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getOutputStream(), body);
    }
}
