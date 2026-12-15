package com.nasrotech.exposphere.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.entities.Enquiry;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.service.EnquiryMailer;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Sub-module 3.4: emails go out in the background only after the enquiry is stored (TC-3.4-01, 02, 03, 06).
 * Not transactional (the emails need committed rows), so each test deletes what it stored.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"app.enquiries.enabled=true", "app.mail.notify-to=team@example.com"})
class EnquiryEmailFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private EnquiryRepository repository;

    @MockitoBean
    private EnquiryMailer mailer;

    @AfterEach
    void cleanUp() {
        repository.deleteAll();
    }

    private ResultActions send(Map<String, Object> body) throws Exception {
        String address = "10.7." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250);
        return mockMvc.perform(post(EnquiryControllerTest.URL).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)).with(r -> {
                    r.setRemoteAddr(address);
                    return r;
                }));
    }

    private Enquiry only() {
        return repository.findAll().getFirst();
    }

    @Test // TC-3.4-01
    void bothEmailsAreSentAndRecorded() throws Exception {
        when(mailer.send(any())).thenReturn(true);
        send(EnquiryControllerTest.body()).andExpect(status().isCreated());
        String reference = only().getReference();
        verify(mailer, timeout(5_000)).send(argThat(m -> m.kind().equals("notification") && m.reference().equals(reference)));
        verify(mailer, timeout(5_000)).send(argThat(m -> m.kind().equals("acknowledgement") && m.reference().equals(reference)));
        Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
        while ((only().getNotifiedAt() == null || only().getAcknowledgedAt() == null)
                && Instant.now().isBefore(deadline)) {
            Thread.sleep(50);
        }
        assertThat(only().getNotifiedAt()).isNotNull();
        assertThat(only().getAcknowledgedAt()).isNotNull();
    }

    @Test // TC-3.4-03: a mail failure never loses or blocks the enquiry
    void mailFailureStillStoresTheEnquiry() throws Exception {
        when(mailer.send(any())).thenThrow(new MailSendException("SMTP down"));
        send(EnquiryControllerTest.body()).andExpect(status().isCreated());
        verify(mailer, timeout(5_000).times(2)).send(any());
        assertThat(repository.count()).isEqualTo(1);
        assertThat(only().getNotifiedAt()).isNull();
        assertThat(only().getAcknowledgedAt()).isNull();
    }

    @Test // TC-3.4-06: honeypot drop → no email
    void spamGetsNoEmail() throws Exception {
        Map<String, Object> body = EnquiryControllerTest.body();
        body.put("website", "https://spam.example");
        send(body).andExpect(status().isCreated());
        verify(mailer, after(1_000).never()).send(any());
    }

    @Test // TC-3.4-06: a duplicate does not send the emails again
    void duplicateGetsNoSecondEmail() throws Exception {
        when(mailer.send(any())).thenReturn(true);
        Map<String, Object> body = EnquiryControllerTest.body();
        send(body).andExpect(status().isCreated());
        send(body).andExpect(status().isOk());
        verify(mailer, after(1_000).times(2)).send(any());
    }

    @Test // TC-3.4-02: nothing stored → no email
    void invalidEnquiryGetsNoEmail() throws Exception {
        Map<String, Object> body = EnquiryControllerTest.body();
        body.put("email", "nope");
        send(body).andExpect(status().isBadRequest());
        verify(mailer, after(1_000).never()).send(any());
    }
}
