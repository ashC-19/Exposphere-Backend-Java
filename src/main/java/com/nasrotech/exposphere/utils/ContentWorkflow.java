package com.nasrotech.exposphere.utils;

import com.nasrotech.exposphere.enums.ContentAction;
import com.nasrotech.exposphere.enums.ContentStatus;
import java.util.ArrayList;
import java.util.List;

/**
 * The approval workflow (Q-5.2-1): Draft → In review → Approved → Published → Archived. Returning sends a record
 * back to Draft; unpublishing takes the live version off the website (Published → Approved); archiving takes it off
 * and parks it; restoring brings an archived record back as a Draft.
 */
public final class ContentWorkflow {

    private ContentWorkflow() {}

    /** Actions possible from this state, for an ADMIN or a STAFF member. */
    public static List<ContentAction> allowed(ContentStatus status, boolean live, boolean admin) {
        List<ContentAction> actions = new ArrayList<>();
        switch (status) {
            case DRAFT -> actions.add(ContentAction.SUBMIT);
            case IN_REVIEW -> {
                actions.add(ContentAction.RETURN);
                actions.add(ContentAction.APPROVE);
            }
            case APPROVED -> {
                actions.add(ContentAction.RETURN);
                actions.add(ContentAction.PUBLISH);
            }
            case PUBLISHED, ARCHIVED -> { }
        }
        if (live) {
            actions.add(ContentAction.UNPUBLISH);
        }
        if (status == ContentStatus.ARCHIVED) {
            actions.add(ContentAction.RESTORE);
        } else {
            actions.add(ContentAction.ARCHIVE);
        }
        return actions.stream().filter(a -> admin || !a.adminOnly()).toList();
    }

    /** The status after an action (live state is handled by the caller). */
    public static ContentStatus next(ContentStatus status, ContentAction action) {
        return switch (action) {
            case SUBMIT -> ContentStatus.IN_REVIEW;
            case RETURN, RESTORE -> ContentStatus.DRAFT;
            case APPROVE -> ContentStatus.APPROVED;
            case PUBLISH -> ContentStatus.PUBLISHED;
            case UNPUBLISH -> status == ContentStatus.PUBLISHED ? ContentStatus.APPROVED : status;
            case ARCHIVE -> ContentStatus.ARCHIVED;
        };
    }
}
