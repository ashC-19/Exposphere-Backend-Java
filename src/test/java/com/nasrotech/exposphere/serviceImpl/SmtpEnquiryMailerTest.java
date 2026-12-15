package com.nasrotech.exposphere.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nasrotech.exposphere.models.EmailMessage;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSender;

/** Sub-module 3.4: what goes over SMTP (TC-3.4-05). */
class SmtpEnquiryMailerTest {

    @Test
    void sendsTextAndHtmlFromTheConfiguredAddress() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        EmailMessage mail = new EmailMessage("notification", "EXP-2612-7K3M9Q", List.of("team@example.com"),
                "asha.rao@example.com", "New enquiry EXP-2612-7K3M9Q: Event enquiry", "plain ₹", "<p>html ₹</p>");

        assertThat(new SmtpEnquiryMailer(sender, "no-reply@example.com").send(mail)).isTrue();

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(sent.capture());
        MimeMessage m = sent.getValue();
        m.saveChanges();
        assertThat(((InternetAddress) m.getFrom()[0]).getAddress()).isEqualTo("no-reply@example.com");
        assertThat(((InternetAddress) m.getFrom()[0]).getPersonal()).isEqualTo("ExpoSphere Events");
        assertThat(m.getAllRecipients()).extracting(Object::toString).containsExactly("team@example.com");
        assertThat(m.getReplyTo()).extracting(Object::toString).containsExactly("asha.rao@example.com");
        assertThat(m.getSubject()).isEqualTo("New enquiry EXP-2612-7K3M9Q: Event enquiry");
        assertThat(m.getContent()).isInstanceOf(Multipart.class); // plain text and HTML alternatives
    }
}
