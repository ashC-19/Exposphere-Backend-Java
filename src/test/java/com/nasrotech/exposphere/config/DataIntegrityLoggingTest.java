package com.nasrotech.exposphere.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

/** Sub-module 3.2 (Phase 1 carry-over): database rule violations are logged by constraint name only (TC-3.2-10). */
@ExtendWith(OutputCaptureExtension.class)
class DataIntegrityLoggingTest {

    @Test // TC-3.2-10
    void onlyTheConstraintNameIsLogged(CapturedOutput output) {
        String dbMessage = "ERROR: duplicate key value violates unique constraint \"uq_enquiries_reference\""
                + " Detail: Key (email)=(asha.rao@example.com) already exists.";
        DataIntegrityViolationException ex = new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException(dbMessage, new SQLException(dbMessage), "uq_enquiries_reference"));

        var response = new GlobalExceptionHandler().handleDataIntegrity(ex, new MockHttpServletRequest("POST", "/x"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(output.getAll())
                .contains("Data integrity violation", "uq_enquiries_reference")
                .doesNotContain("asha.rao@example.com", "Detail", "duplicate key");
    }

    @Test // no constraint name available: still nothing from the database message
    void unknownConstraintLogsNoDetails(CapturedOutput output) {
        DataIntegrityViolationException ex = new DataIntegrityViolationException("value (asha@example.com) too long");
        new GlobalExceptionHandler().handleDataIntegrity(ex, new MockHttpServletRequest("POST", "/x"));
        assertThat(output.getAll()).contains("Data integrity violation").doesNotContain("asha@example.com");
    }
}
