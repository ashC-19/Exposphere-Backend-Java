package com.nasrotech.exposphere.config;

import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Browser access (CORS): only the configured frontends may call the API from a web page. Requests from any
 * other origin get 403. Wildcards are refused at startup so a misconfiguration can never open the API to every site.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    static final String WILDCARD_MESSAGE = "CORS_ALLOWED_ORIGINS must list exact origins, e.g. "
            + "http://localhost:3000,https://www.exposphere.in. Wildcards (*) are not allowed.";

    private final AppProperties props;

    public WebConfig(AppProperties props) {
        requireExactOrigins(props.getCors().getAllowedOrigins());
        this.props = props;
    }

    static void requireExactOrigins(List<String> origins) {
        if (origins.isEmpty() || origins.stream().anyMatch(origin -> origin.isBlank() || origin.contains("*"))) {
            throw new IllegalStateException(WILDCARD_MESSAGE);
        }
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        AppProperties.Cors cors = props.getCors();
        registry.addMapping("/**")
                .allowedOrigins(cors.getAllowedOrigins().stream().map(String::trim).toArray(String[]::new))
                .allowedMethods(cors.getAllowedMethods().toArray(String[]::new))
                .allowedHeaders("*")
                .exposedHeaders(CorrelationIdFilter.HDR, "Retry-After", "X-Total-Elements", "X-Total-Pages", "X-Page", "X-Size")
                .allowCredentials(false);
    }
}
