package com.nasrotech.exposphere.enums;

import lombok.Getter;

@Getter
public enum ErrorCode {
    VALIDATION_ERROR("VAL_001"),
    MALFORMED_JSON("REQ_001"),
    MISSING_PARAM("REQ_002"),
    METHOD_NOT_ALLOWED("REQ_003"),
    UNSUPPORTED_MEDIA_TYPE("REQ_004"),
    PAYLOAD_TOO_LARGE("REQ_413"),
    RATE_LIMITED("REQ_429"),
    RESOURCE_NOT_FOUND("RES_404"),
    DUPLICATE_RESOURCE("RES_409"),
    DATA_INTEGRITY("DB_409"),
    DATABASE_ERROR("DB_500"),
    ACCESS_DENIED("SEC_403"),
    AUTH_FAILED("SEC_401"),
    CSRF_INVALID("SEC_419"),
    PASSWORD_CHANGE_REQUIRED("SEC_428"),
    SESSION_EXPIRED("SEC_440"),
    BUSINESS_RULE("BUS_400"),
    INTERNAL_ERROR("GEN_500"),
    SERVICE_UNAVAILABLE("GEN_503"),
    SUBMITTED_TOO_FAST("ENQ_400"),
    ENQUIRIES_UNAVAILABLE("ENQ_503");

    private final String code;

    ErrorCode(String code) {
        this.code = code;
    }
}
