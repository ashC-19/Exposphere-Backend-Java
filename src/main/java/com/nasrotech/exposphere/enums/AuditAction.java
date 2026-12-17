package com.nasrotech.exposphere.enums;

/** Sensitive actions written to the audit log (X4-3). Stored by name: never rename a constant, only add. */
public enum AuditAction {
    SIGN_IN,
    SIGN_IN_FAILED,
    ACCOUNT_LOCKED,
    SIGN_OUT,
    PASSWORD_CHANGED,
    USER_CREATED,
    USER_UPDATED,
    USER_DISABLED,
    USER_ENABLED,
    USER_ROLE_CHANGED,
    USER_PASSWORD_RESET,
    ENQUIRY_STATUS_CHANGED,
    ENQUIRY_ASSIGNED,
    ENQUIRY_NOTE_ADDED,
    ENQUIRY_ACKNOWLEDGEMENT_RESENT,
    ENQUIRY_DELETED,
    MEDIA_UPLOADED,
    MEDIA_UPDATED,
    MEDIA_DELETED,
    ENQUIRIES_PURGED
}
