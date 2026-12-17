package com.nasrotech.exposphere.enums;

/** What staff can do to a project or gallery image (Q-5.2-1). STAFF: submit and return; ADMIN: everything. */
public enum ContentAction {
    SUBMIT,
    RETURN,
    APPROVE,
    PUBLISH,
    UNPUBLISH,
    ARCHIVE,
    RESTORE;

    public boolean adminOnly() {
        return this != SUBMIT && this != RETURN;
    }
}
