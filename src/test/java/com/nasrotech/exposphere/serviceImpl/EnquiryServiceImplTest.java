package com.nasrotech.exposphere.serviceImpl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.nasrotech.exposphere.config.AppConfig;
import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.models.EnquiryRequest;
import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.service.EnquiryNotificationService;
import com.nasrotech.exposphere.service.PublicContentService;
import com.nasrotech.exposphere.service.EnquiryReferenceService;
import com.nasrotech.exposphere.utils.EnquiryRateLimiter;
import com.nasrotech.exposphere.utils.EnquiryReferenceGenerator;
import com.nasrotech.exposphere.utils.EnquiryValidator;
import com.nasrotech.exposphere.utils.EnquiryValidatorTest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

/** Sub-module 3.4: emails only after the enquiry is stored (TC-3.4-02). */
class EnquiryServiceImplTest {

    @Test // TC-3.4-02: a failed save never sends an email
    void failedSaveSendsNoEmail() {
        AppProperties props = new AppProperties();
        props.getEnquiries().setEnabled(true);
        Clock clock = Clock.systemUTC();
        EnquiryRepository repository = mock(EnquiryRepository.class);
        EnquiryReferenceService references = mock(EnquiryReferenceService.class);
        EnquiryNotificationService notifications = mock(EnquiryNotificationService.class);
        when(references.nextFreeReference()).thenReturn("EXP-2612-AAAAAA");
        when(repository.saveAndFlush(any())).thenThrow(new DataAccessResourceFailureException("down"));
        EnquiryServiceImpl service = new EnquiryServiceImpl(props, new EnquiryValidator(clock), repository, references,
                new AppConfig().modelMapper(), clock,
                new EnquiryRateLimiter(clock, 5, Duration.ofMinutes(10), 20, Duration.ofDays(1)),
                new EnquiryReferenceGenerator(clock, new SecureRandom()), notifications,
                mock(PublicContentService.class));

        EnquiryRequest request = EnquiryValidatorTest.valid();
        request.setFillTimeMs(8_000L);
        assertThatThrownBy(() -> service.submit(request, "10.0.0.1"))
                .isInstanceOf(DataAccessResourceFailureException.class);
        verifyNoInteractions(notifications);
    }
}
