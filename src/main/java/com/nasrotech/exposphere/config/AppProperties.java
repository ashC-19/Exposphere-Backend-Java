package com.nasrotech.exposphere.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/**
 * Typed access to the {@code app.*} settings in application.properties.
 * Add a nested class per feature area instead of scattering {@code @Value} fields.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private OpenApi openapi = new OpenApi();
    private Cors cors = new Cors();

    @Getter
    @Setter
    public static class OpenApi {
        private String title = "API";
        private String description = "";
        private String version = "v1";
        private String contactName;
        private String contactEmail;
        /** Public base URL shown in Swagger. Empty means "use the request URL". */
        private String serverUrl;
    }

    @Getter
    @Setter
    public static class Cors {
        /** Exact origins only (scheme, host and port). Wildcards are rejected at startup by WebConfig. */
        private List<String> allowedOrigins = List.of("http://localhost:3000", "http://localhost:3001");
        private List<String> allowedMethods = List.of("GET", "POST", "PUT", "DELETE", "OPTIONS");
    }
}
