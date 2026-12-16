package com.nasrotech.exposphere.service;

/** Deletes enquiries older than the retention period (Q-4.2-3). Off while the period is 0 (not yet set). */
public interface EnquiryRetentionService {

    /** @return how many enquiries were deleted */
    int purgeExpired();
}
