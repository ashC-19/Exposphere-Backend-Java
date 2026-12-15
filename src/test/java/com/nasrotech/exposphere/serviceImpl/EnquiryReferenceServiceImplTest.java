package com.nasrotech.exposphere.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.utils.EnquiryReferenceGenerator;
import org.junit.jupiter.api.Test;

/** Sub-module 3.1: a reference that already exists is replaced by a new one (TC-3.1-06). */
class EnquiryReferenceServiceImplTest {

    private final EnquiryRepository repository = mock(EnquiryRepository.class);
    private final EnquiryReferenceGenerator generator = mock(EnquiryReferenceGenerator.class);
    private final EnquiryReferenceServiceImpl service = new EnquiryReferenceServiceImpl(generator, repository);

    @Test // TC-3.1-06
    void returnsTheFirstFreeReference() {
        when(generator.next()).thenReturn("EXP-2612-AAAAAA");
        assertThat(service.nextFreeReference()).isEqualTo("EXP-2612-AAAAAA");
    }

    @Test // TC-3.1-06
    void aClashIsRetriedWithANewReference() {
        when(generator.next()).thenReturn("EXP-2612-TAKENN", "EXP-2612-FREEEE");
        when(repository.existsByReference("EXP-2612-TAKENN")).thenReturn(true);

        assertThat(service.nextFreeReference()).isEqualTo("EXP-2612-FREEEE");
        verify(generator, times(2)).next();
    }

    @Test // TC-3.1-06: never loops forever
    void givesUpWithAClearErrorAfterFiveClashes() {
        when(generator.next()).thenReturn("EXP-2612-TAKENN");
        when(repository.existsByReference("EXP-2612-TAKENN")).thenReturn(true);

        assertThatThrownBy(service::nextFreeReference)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No free enquiry reference after 5 attempts");
        verify(generator, times(5)).next();
    }
}
