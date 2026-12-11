package com.nasrotech.exposphere.exceptions;

import com.nasrotech.exposphere.enums.ErrorCode;

import lombok.Getter;

/** A rule of the application was violated. Returned to the client as HTTP 400 with the given code. */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }
}
