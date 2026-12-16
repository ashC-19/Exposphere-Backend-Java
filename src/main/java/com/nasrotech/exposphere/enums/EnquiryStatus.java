package com.nasrotech.exposphere.enums;

/** Enquiry status (Q-4.2-1). Allowed moves are in EnquiryWorkflow. Stored by name: never rename, only add. */
public enum EnquiryStatus {
    NEW,
    IN_PROGRESS,
    CONTACTED,
    CLOSED,
    SPAM
}
