package com.nasrotech.exposphere.service;

import com.nasrotech.exposphere.models.EmailMessage;

/** Sends enquiry emails (3.4). */
public interface EnquiryMailer {

    /**
     * @return true when the email was handed to the mail server; false when nothing was delivered on purpose
     *         (development mode)
     * @throws RuntimeException when sending failed
     */
    boolean send(EmailMessage message);
}
