package com.nasrotech.exposphere.models;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/** The envelope every endpoint returns. Build it with ResponseBuilder, not by hand. */
@Getter
@Setter
@ToString
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Standard application response wrapper")
public class BaseResponse {

    @Schema(description = "Http status code", example = "200")
    private String status;

    @Schema(description = "Primary payload; type depends on endpoint")
    private List<? extends Object> respBody;

    @Schema(description = "List of error objects")
    private List<Map<String, Object>> errors;

    @Schema(description = "Human-readable message", example = "Operation successful")
    private String message;
}
