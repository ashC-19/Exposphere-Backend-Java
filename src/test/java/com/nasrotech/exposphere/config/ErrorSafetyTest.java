package com.nasrotech.exposphere.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.utils.ResponseBuilder;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;

/**
 * Sub-module 1.2: errors must be safe for the client and must not leak user-entered values into the logs
 * (TC-1.2-08 to 10). DEBUG is switched on for the handler so that debug log lines are checked too.
 */
@SpringBootTest(properties = "logging.level.com.nasrotech.exposphere.config.GlobalExceptionHandler=DEBUG")
@AutoConfigureMockMvc
@ActiveProfiles("local")
@ExtendWith(OutputCaptureExtension.class)
@Import(ErrorSafetyTest.FailingController.class)
class ErrorSafetyTest {

    private static final String SECRET = "secret-internal-detail";
    private static final String USER_EMAIL = "jane.doe@example";

    @Autowired
    private MockMvc mockMvc;

    @Test // TC-1.2-08
    void unexpectedErrorReturnsAGenericMessageOnly() throws Exception {
        String body = mockMvc.perform(get("/test-safety/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.errors[0].code").value("GEN_500"))
                .andExpect(jsonPath("$.errors[0].message")
                        .value("An unexpected error occurred. Please contact support."))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain(SECRET, "RuntimeException", "at com.", "Exception");
    }

    @Test // TC-1.2-09
    void unexpectedErrorIsLoggedWithTheCorrelationId(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/test-safety/boom").header(CorrelationIdFilter.HDR, "corr-boom-42"));

        assertThat(output.getAll()).containsPattern("ERROR.*corr-boom-42.*Unexpected error");
    }

    @Test // TC-1.2-10
    void userEnteredValuesAreNotLogged(CapturedOutput output) throws Exception {
        mockMvc.perform(post("/test-safety/contact")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + USER_EMAIL + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("email"));

        assertThat(output.getAll()).contains("email").doesNotContain(USER_EMAIL);
    }

    record ContactRequest(@Email(regexp = ".+@.+\\..+", message = "email is invalid") String email) {
    }

    @TestConfiguration
    @RestController
    static class FailingController {

        @GetMapping("/test-safety/boom")
        ResponseEntity<BaseResponse> boom() {
            throw new IllegalStateException(SECRET);
        }

        @PostMapping("/test-safety/contact")
        ResponseEntity<BaseResponse> contact(@Valid @RequestBody ContactRequest request) {
            return ResponseBuilder.success(java.util.List.of("ok"), "OK");
        }
    }
}
