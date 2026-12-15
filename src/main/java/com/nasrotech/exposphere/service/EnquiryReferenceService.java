package com.nasrotech.exposphere.service;

/** Hands out enquiry references (EXP-YYMM-XXXXXX) that are not used yet. */
public interface EnquiryReferenceService {

    String nextFreeReference();
}
