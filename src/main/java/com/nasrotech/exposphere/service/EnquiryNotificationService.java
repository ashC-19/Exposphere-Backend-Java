package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.entities.Enquiry;

/** Emails about a stored enquiry (3.4): the internal notification and the visitor's acknowledgement. */
public interface EnquiryNotificationService {

    /** Called only after the enquiry is committed; runs in the background and never throws to the caller. */
    void enquiryStored(Enquiry enquiry);

    /** Outcome of sending one email now. */
    enum Delivery { SENT, DEVELOPMENT_MODE, FAILED }

    /** Sends the acknowledgement again, now (4.2, staff action). Records acknowledged_at when delivered. */
    Delivery resendAcknowledgement(Enquiry enquiry);
}
