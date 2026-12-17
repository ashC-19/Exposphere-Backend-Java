package com.nasrotech.exposphere.config;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.exceptions.BusinessException;
import com.nasrotech.exposphere.exceptions.ConflictException;
import com.nasrotech.exposphere.exceptions.EnquiriesUnavailableException;
import com.nasrotech.exposphere.exceptions.EnquiryValidationException;
import com.nasrotech.exposphere.exceptions.FieldValidationException;
import com.nasrotech.exposphere.exceptions.ResourceNotFoundException;
import com.nasrotech.exposphere.exceptions.SignInFailedException;
import com.nasrotech.exposphere.exceptions.SubmittedTooFastException;
import com.nasrotech.exposphere.exceptions.TooManyEnquiriesException;
import com.nasrotech.exposphere.exceptions.TooManySignInsException;
import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.utils.ResponseBuilder;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;

/**
 * Turns every exception into a BaseResponse with coded error items.
 * Each item carries the correlation id set by CorrelationIdFilter, whether the client sent one or not.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Validation on @RequestBody DTOs
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<BaseResponse> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<Map<String, Object>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> item(ErrorCode.VALIDATION_ERROR, fe.getDefaultMessage(),
                        fe.getField(), fe.getRejectedValue(), request))
                .toList();
        log.debug("Validation failed on fields: {}", fieldNames(errors));
        return ResponseBuilder.error(HttpStatus.BAD_REQUEST, "Validation error", errors);
    }

    // Validation on @RequestParam / @PathVariable in a @Validated controller
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<BaseResponse> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        List<Map<String, Object>> errors = ex.getConstraintViolations().stream()
                .map(cv -> item(ErrorCode.VALIDATION_ERROR, cv.getMessage(),
                        propertyName(cv), cv.getInvalidValue(), request))
                .toList();
        log.debug("Constraint violation on fields: {}", fieldNames(errors));
        return ResponseBuilder.error(HttpStatus.BAD_REQUEST, "Validation error", errors);
    }

    // Validation on @RequestParam / @PathVariable in a controller without @Validated
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<BaseResponse> handleHandlerMethodValidation(
            HandlerMethodValidationException ex, HttpServletRequest request) {
        List<Map<String, Object>> errors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> item(ErrorCode.VALIDATION_ERROR, error.getDefaultMessage(),
                                result.getMethodParameter().getParameterName(), result.getArgument(), request)))
                .toList();
        log.debug("Method validation failed on fields: {}", fieldNames(errors));
        return ResponseBuilder.error(HttpStatus.BAD_REQUEST, "Validation error", errors);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<BaseResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return single(HttpStatus.BAD_REQUEST, "Validation error",
                item(ErrorCode.VALIDATION_ERROR, "Type mismatch for parameter '" + ex.getName() + "'",
                        ex.getName(), ex.getValue(), request));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<BaseResponse> handleNotReadable(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        // The parser message can quote parts of the request body, so it is not logged.
        log.debug("Malformed JSON request body");
        return single(HttpStatus.BAD_REQUEST, "Malformed request",
                item(ErrorCode.MALFORMED_JSON, "Malformed JSON request body", request));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<BaseResponse> handleMissingParam(
            MissingServletRequestParameterException ex, HttpServletRequest request) {
        return single(HttpStatus.BAD_REQUEST, "Missing parameter",
                item(ErrorCode.MISSING_PARAM, "Missing required parameter: " + ex.getParameterName(),
                        ex.getParameterName(), null, request));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<BaseResponse> handleMethodNotAllowed(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        return single(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed",
                item(ErrorCode.METHOD_NOT_ALLOWED, "Method not allowed: " + ex.getMethod(), request));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<BaseResponse> handleUnsupportedMediaType(
            HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        return single(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type",
                item(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "Unsupported content type: " + ex.getContentType(), request));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<BaseResponse> handleResourceNotFound(
            ResourceNotFoundException ex, HttpServletRequest request) {
        return single(HttpStatus.NOT_FOUND, "Not found",
                item(ErrorCode.RESOURCE_NOT_FOUND, ex.getMessage(), request));
    }

    // Unknown URL
    @ExceptionHandler({ NoHandlerFoundException.class, NoResourceFoundException.class })
    public ResponseEntity<BaseResponse> handleNoHandlerFound(Exception ex, HttpServletRequest request) {
        return single(HttpStatus.NOT_FOUND, "Not found",
                item(ErrorCode.RESOURCE_NOT_FOUND, "No handler found for: " + request.getRequestURI(), request));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<BaseResponse> handleDataIntegrity(
            DataIntegrityViolationException ex, HttpServletRequest request) {
        // The database message can quote the rejected values (personal data), so only the constraint name is logged.
        log.warn("Data integrity violation (constraint: {})", constraintName(ex));
        return single(HttpStatus.CONFLICT, "Conflict",
                item(ErrorCode.DATA_INTEGRITY, "The request conflicts with existing data", request));
    }

    // Enquiry form fields: one item per field with the form's message; values are never echoed or logged.
    @ExceptionHandler(EnquiryValidationException.class)
    public ResponseEntity<BaseResponse> handleEnquiryValidation(
            EnquiryValidationException ex, HttpServletRequest request) {
        List<Map<String, Object>> errors = ex.getFieldErrors().entrySet().stream()
                .map(e -> item(ErrorCode.VALIDATION_ERROR, e.getValue(), e.getKey(), null, request))
                .toList();
        log.info("Enquiry rejected; invalid fields: {}", ex.getFieldErrors().keySet());
        return ResponseBuilder.error(HttpStatus.BAD_REQUEST, "Validation error", errors);
    }

    @ExceptionHandler(TooManyEnquiriesException.class)
    public ResponseEntity<BaseResponse> handleTooManyEnquiries(
            TooManyEnquiriesException ex, HttpServletRequest request) {
        return tooMany(ex.getRetryAfter(), "You have sent several enquiries in a short time. Please try again in %s.",
                request);
    }

    @ExceptionHandler(TooManySignInsException.class)
    public ResponseEntity<BaseResponse> handleTooManySignIns(TooManySignInsException ex, HttpServletRequest request) {
        return tooMany(ex.getRetryAfter(), "Too many sign-in attempts from this network. Please try again in %s.",
                request);
    }

    private ResponseEntity<BaseResponse> tooMany(java.time.Duration retryAfter, String template,
            HttpServletRequest request) {
        long seconds = Math.max(1, (retryAfter.toMillis() + 999) / 1000);
        long minutes = (seconds + 59) / 60;
        String wait = minutes >= 120 ? ((minutes + 59) / 60) + " hours" : minutes == 1 ? "1 minute" : minutes + " minutes";
        ResponseEntity<BaseResponse> response = single(HttpStatus.TOO_MANY_REQUESTS, "Too many requests",
                item(ErrorCode.RATE_LIMITED, String.format(template, wait), request));
        return ResponseEntity.status(response.getStatusCode())
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                .body(response.getBody());
    }

    // Sign-in refused (4.1): one message for every reason, so nobody can find out which accounts exist.
    @ExceptionHandler(SignInFailedException.class)
    public ResponseEntity<BaseResponse> handleSignInFailed(SignInFailedException ex, HttpServletRequest request) {
        return single(HttpStatus.UNAUTHORIZED, "Unauthorized", item(ErrorCode.AUTH_FAILED, ex.getMessage(), request));
    }

    // Field errors for admin requests (passwords among them): messages only, values never echoed or logged.
    @ExceptionHandler(FieldValidationException.class)
    public ResponseEntity<BaseResponse> handleFieldValidation(FieldValidationException ex, HttpServletRequest request) {
        List<Map<String, Object>> errors = ex.getFieldErrors().entrySet().stream()
                .map(e -> item(ErrorCode.VALIDATION_ERROR, e.getValue(), e.getKey(), null, request))
                .toList();
        log.debug("Request rejected; invalid fields: {}", ex.getFieldErrors().keySet());
        return ResponseBuilder.error(HttpStatus.BAD_REQUEST, "Validation error", errors);
    }

    // An upload above the multipart limit (5.1): the same message as the library's own size check.
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<BaseResponse> handleUploadTooLarge(Exception ex, HttpServletRequest request) {
        return ResponseBuilder.error(HttpStatus.BAD_REQUEST, "Validation error", List.of(
                item(ErrorCode.VALIDATION_ERROR, "The file is larger than 20 MB.", "file", null, request)));
    }

    // A role check on a controller method (@PreAuthorize) refused the signed-in user.
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<BaseResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return single(HttpStatus.FORBIDDEN, "Forbidden",
                item(ErrorCode.ACCESS_DENIED, "You do not have permission to do this.", request));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<BaseResponse> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return single(HttpStatus.UNAUTHORIZED, "Unauthorized", item(ErrorCode.AUTH_FAILED, "Please sign in.", request));
    }

    @ExceptionHandler(SubmittedTooFastException.class)
    public ResponseEntity<BaseResponse> handleTooFast(SubmittedTooFastException ex, HttpServletRequest request) {
        return single(HttpStatus.BAD_REQUEST, "Please send again",
                item(ErrorCode.SUBMITTED_TOO_FAST, ex.getMessage(), request));
    }

    @ExceptionHandler(EnquiriesUnavailableException.class)
    public ResponseEntity<BaseResponse> handleEnquiriesUnavailable(
            EnquiriesUnavailableException ex, HttpServletRequest request) {
        return single(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable",
                item(ErrorCode.ENQUIRIES_UNAVAILABLE, ex.getMessage(), request));
    }

    // The database cannot be reached: 503 without any connection details.
    @ExceptionHandler({ DataAccessResourceFailureException.class, CannotCreateTransactionException.class })
    public ResponseEntity<BaseResponse> handleDatabaseUnavailable(Exception ex, HttpServletRequest request) {
        log.warn("Database unavailable ({})", ex.getClass().getSimpleName());
        return single(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable",
                item(ErrorCode.SERVICE_UNAVAILABLE, "This service is temporarily unavailable. Please try again later.",
                        request));
    }

    // A duplicate, or a change based on an old version of the record (4.2).
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<BaseResponse> handleConflict(ConflictException ex, HttpServletRequest request) {
        return single(HttpStatus.CONFLICT, "Conflict", item(ex.getErrorCode(), ex.getMessage(), request));
    }

    // Two people saved the same record at the same moment: the database version check caught it.
    @ExceptionHandler(org.springframework.orm.ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<BaseResponse> handleOptimisticLock(Exception ex, HttpServletRequest request) {
        return single(HttpStatus.CONFLICT, "Conflict", item(ErrorCode.CONCURRENT_CHANGE,
                "Someone else changed this record. Reload it and try again.", request));
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<BaseResponse> handleBusiness(BusinessException ex, HttpServletRequest request) {
        return single(HttpStatus.BAD_REQUEST, "Business rule violation",
                item(ex.getErrorCode(), ex.getMessage(), request));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<BaseResponse> handleAll(Exception ex, HttpServletRequest request) {
        log.error("Unexpected error", ex);
        return single(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error",
                item(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred. Please contact support.", request));
    }

    private ResponseEntity<BaseResponse> single(HttpStatus status, String message, Map<String, Object> error) {
        return ResponseBuilder.error(status, message, List.of(error));
    }

    private Map<String, Object> item(ErrorCode code, String message, HttpServletRequest request) {
        return item(code, message, null, null, request);
    }

    private Map<String, Object> item(ErrorCode code, String message, String field, Object rejectedValue,
            HttpServletRequest request) {
        return ResponseBuilder.errorItem(code, message, field, rejectedValue,
                CorrelationIdFilter.currentId(), request.getRequestURI());
    }

    /**
     * Field names only, for logging. Rejected values are user input (names, emails, phone numbers)
     * and must never reach the logs; they are returned to the client in the error items only.
     */
    private List<Object> fieldNames(List<Map<String, Object>> errors) {
        return errors.stream().map(e -> e.getOrDefault("field", "?")).toList();
    }

    /** The violated constraint's name, or "unknown"; never the database message. */
    private static String constraintName(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof org.hibernate.exception.ConstraintViolationException cve && cve.getConstraintName() != null) {
                return cve.getConstraintName();
            }
        }
        return "unknown";
    }

    private String propertyName(ConstraintViolation<?> cv) {
        String path = cv.getPropertyPath() != null ? cv.getPropertyPath().toString() : null;
        if (path == null || path.isBlank()) {
            return null;
        }
        // "search.size" -> "size"
        return path.substring(path.lastIndexOf('.') + 1);
    }
}
