package com.nasrotech.exposphere.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.utils.ResponseBuilder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Refuses enquiry bodies larger than app.enquiries.max-request-bytes (16 KB) with 413 REQ_413 before anything reads
 * them. A body without a declared length is cut off at the same limit, which makes it unreadable JSON (400).
 */
@Component
public class EnquiryRequestSizeFilter extends OncePerRequestFilter {

    static final String PATH = "/api/v1/enquiries";

    private final AppProperties props;
    private final ObjectMapper objectMapper;

    public EnquiryRequestSizeFilter(AppProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !PATH.equals(request.getRequestURI()) || !"POST".equals(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        int limit = props.getEnquiries().getMaxRequestBytes();
        long declared = request.getContentLengthLong();
        if (declared > limit) {
            BaseResponse body = ResponseBuilder.error(HttpStatus.PAYLOAD_TOO_LARGE, "Request too large",
                    List.of(ResponseBuilder.errorItem(ErrorCode.PAYLOAD_TOO_LARGE,
                            "The enquiry is too large to send", null, null,
                            CorrelationIdFilter.currentId(), request.getRequestURI()))).getBody();
            response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getOutputStream(), body);
            return;
        }
        chain.doFilter(declared < 0 ? new LimitedRequest(request, limit) : request, response);
    }

    /** Stops reading after the limit: the JSON is then incomplete and rejected as malformed. */
    private static final class LimitedRequest extends HttpServletRequestWrapper {
        private final int limit;

        LimitedRequest(HttpServletRequest request, int limit) {
            super(request);
            this.limit = limit;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            ServletInputStream in = super.getInputStream();
            return new ServletInputStream() {
                private int read;

                @Override
                public int read() throws IOException {
                    if (read >= limit) {
                        return -1;
                    }
                    int b = in.read();
                    if (b >= 0) {
                        read++;
                    }
                    return b;
                }

                @Override
                public boolean isFinished() {
                    return read >= limit || in.isFinished();
                }

                @Override
                public boolean isReady() {
                    return in.isReady();
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    in.setReadListener(listener);
                }
            };
        }
    }
}
