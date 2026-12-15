package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.models.EmailMessage;
import com.nasrotech.exposphere.service.EnquiryMailer;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/** Real sending over SMTP (MAIL_ENABLED=true): plain text and HTML alternatives, sent as "ExpoSphere Events". */
public class SmtpEnquiryMailer implements EnquiryMailer {

    static final String SENDER_NAME = "ExpoSphere Events";

    private final JavaMailSender sender;
    private final String from;

    public SmtpEnquiryMailer(JavaMailSender sender, String from) {
        this.sender = sender;
        this.from = from;
    }

    @Override
    public boolean send(EmailMessage message) {
        MimeMessage mime = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
            helper.setFrom(from, SENDER_NAME);
            helper.setTo(message.to().toArray(String[]::new));
            if (message.replyTo() != null) {
                helper.setReplyTo(message.replyTo());
            }
            helper.setSubject(message.subject());
            helper.setText(message.text(), message.html());
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new MailPreparationException("Email could not be prepared", e);
        }
        sender.send(mime);
        return true;
    }
}
