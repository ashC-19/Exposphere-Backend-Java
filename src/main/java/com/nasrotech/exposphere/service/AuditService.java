package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.enums.AuditAction;

/** Writes the audit log (X4-3): who, what, when and which record. Never personal enquiry data. */
public interface AuditService {

    /** Records an action by the signed-in staff member (or "system" when nobody is signed in). */
    void record(AuditAction action, String targetType, String targetRef, String detail);

    /** Records an action for an explicit actor, e.g. during sign-in or from a command. */
    void recordAs(Long actorUserId, String actorLabel, AuditAction action, String targetType, String targetRef,
            String detail);
}
