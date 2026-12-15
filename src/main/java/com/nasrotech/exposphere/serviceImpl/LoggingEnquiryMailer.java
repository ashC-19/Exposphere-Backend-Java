package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.models.EmailMessage;
import com.nasrotech.exposphere.service.EnquiryMailer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Development mode (MAIL_ENABLED=false): delivers nothing and logs only the kind and the reference (3.4). */
public class LoggingEnquiryMailer implements EnquiryMailer {

    private static final Logger log = LoggerFactory.getLogger(LoggingEnquiryMailer.class);

    @Override
    public boolean send(EmailMessage message) {
        String kind = Character.toUpperCase(message.kind().charAt(0)) + message.kind().substring(1);
        log.info("{} email for {} not sent (development mode, MAIL_ENABLED=false)", kind, message.reference());
        return false;
    }
}
