package com.nasrotech.exposphere.utils;

import static com.nasrotech.exposphere.enums.EnquiryStatus.CLOSED;
import static com.nasrotech.exposphere.enums.EnquiryStatus.CONTACTED;
import static com.nasrotech.exposphere.enums.EnquiryStatus.IN_PROGRESS;
import static com.nasrotech.exposphere.enums.EnquiryStatus.NEW;
import static com.nasrotech.exposphere.enums.EnquiryStatus.SPAM;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Q-4.2-1: New → In progress → Contacted → Closed; Spam from any other status; Closed and Spam reopen to In progress. */
class EnquiryWorkflowTest {

    @Test
    void allowedMovesMatchTheApprovedWorkflow() {
        assertThat(EnquiryWorkflow.next(NEW)).containsExactly(IN_PROGRESS, SPAM);
        assertThat(EnquiryWorkflow.next(IN_PROGRESS)).containsExactly(CONTACTED, SPAM);
        assertThat(EnquiryWorkflow.next(CONTACTED)).containsExactly(CLOSED, SPAM);
        assertThat(EnquiryWorkflow.next(CLOSED)).containsExactly(IN_PROGRESS, SPAM);
        assertThat(EnquiryWorkflow.next(SPAM)).containsExactly(IN_PROGRESS);
    }

    @Test
    void labelsAreForPeople() {
        assertThat(EnquiryWorkflow.label(IN_PROGRESS)).isEqualTo("In progress");
        assertThat(EnquiryWorkflow.label(NEW)).isEqualTo("New");
    }

    @Test
    void noStatusCanMoveToItself() {
        for (var status : com.nasrotech.exposphere.enums.EnquiryStatus.values()) {
            assertThat(EnquiryWorkflow.next(status)).doesNotContain(status);
        }
    }
}
