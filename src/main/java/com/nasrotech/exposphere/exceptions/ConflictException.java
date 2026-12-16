package com.nasrotech.exposphere.exceptions;

import com.nasrotech.exposphere.enums.ErrorCode;
import lombok.Getter;

/** The request conflicts with the current data: a duplicate, or a change based on an old version (409). */
@Getter
public class ConflictException extends RuntimeException {

    private final ErrorCode errorCode;

    public ConflictException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }
}
