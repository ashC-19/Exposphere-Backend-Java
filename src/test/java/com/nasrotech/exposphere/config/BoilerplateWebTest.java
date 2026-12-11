package com.nasrotech.exposphere.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.enums.ErrorCode;
import com.nasrotech.exposphere.exceptions.BusinessException;
import com.nasrotech.exposphere.exceptions.ResourceNotFoundException;
import com.nasrotech.exposphere.models.BaseResponse;
import com.nasrotech.exposphere.utils.ResponseBuilder;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

/**
 * Exercises the shared web boilerplate (response envelope, error mapping, correlation ids, OpenAPI)
 * through a controller that exists only in the test sources.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import(BoilerplateWebTest.ProbeController.class)
class BoilerplateWebTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void successUsesTheStandardEnvelope() throws Exception {
        mockMvc.perform(get("/test-probe/ok"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("200"))
                .andExpect(jsonPath("$.respBody[0]").value("pong"))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void invalidBodyReturnsFieldErrorsWithTheGeneratedCorrelationId() throws Exception {
        MvcResult result = mockMvc.perform(post("/test-probe/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VAL_001"))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].path").value("/test-probe/echo"))
                .andReturn();

        String headerId = result.getResponse().getHeader(CorrelationIdFilter.HDR);
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(headerId).isNotBlank();
        assertThat(body.at("/errors/0/correlationId").asText()).isEqualTo(headerId);
    }

    @Test
    void clientCorrelationIdIsEchoedInHeaderAndErrorBody() throws Exception {
        mockMvc.perform(get("/test-probe/missing").header(CorrelationIdFilter.HDR, "abc-123"))
                .andExpect(status().isNotFound())
                .andExpect(header().string(CorrelationIdFilter.HDR, "abc-123"))
                .andExpect(jsonPath("$.errors[0].code").value("RES_404"))
                .andExpect(jsonPath("$.errors[0].correlationId").value("abc-123"));
    }

    @Test
    void businessExceptionReturns400WithItsCode() throws Exception {
        mockMvc.perform(get("/test-probe/business"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("BUS_400"));
    }

    @Test
    void malformedJsonIsReported() throws Exception {
        mockMvc.perform(post("/test-probe/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("REQ_001"));
    }

    @Test
    void wrongPathVariableTypeIsAValidationError() throws Exception {
        mockMvc.perform(get("/test-probe/items/{id}", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VAL_001"))
                .andExpect(jsonPath("$.errors[0].field").value("id"));
    }

    @Test
    void unsupportedMethodReturns405() throws Exception {
        mockMvc.perform(delete("/test-probe/ok"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.errors[0].code").value("REQ_003"));
    }

    @Test
    void unknownUrlReturns404InTheStandardEnvelope() throws Exception {
        mockMvc.perform(get("/no-such-endpoint"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("404"))
                .andExpect(jsonPath("$.errors[0].code").value("RES_404"));
    }

    @Test
    void openApiDocumentIsServed() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Exposphere API"));
    }

    record EchoRequest(@NotBlank(message = "name is required") String name) {
    }

    @TestConfiguration
    @RestController
    static class ProbeController {

        @GetMapping("/test-probe/ok")
        ResponseEntity<BaseResponse> ok() {
            return ResponseBuilder.success(java.util.List.of("pong"), "OK");
        }

        @PostMapping("/test-probe/echo")
        ResponseEntity<BaseResponse> echo(@Valid @RequestBody EchoRequest request) {
            return ResponseBuilder.success(java.util.List.of(request), "OK");
        }

        @GetMapping("/test-probe/items/{id}")
        ResponseEntity<BaseResponse> item(@PathVariable Long id) {
            return ResponseBuilder.success(java.util.List.of(id), "OK");
        }

        @GetMapping("/test-probe/missing")
        ResponseEntity<BaseResponse> missing() {
            throw new ResourceNotFoundException("Nothing here");
        }

        @GetMapping("/test-probe/business")
        ResponseEntity<BaseResponse> business() {
            throw new BusinessException(ErrorCode.BUSINESS_RULE, "Rule broken");
        }
    }
}
