package com.nasrotech.exposphere.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Browser access (CORS): only the configured frontends may call the API from a web page. Requests from any
 * other origin get 403. Wildcards are refused at startup so a misconfiguration can never open the API to every site.
 * Since 4.1 the rules are applied by Spring Security's CORS filter (one source for every path):
 * <ul>
 *   <li>{@code /api/v1/auth/**} and {@code /api/v1/admin/**}: the admin app only, with the session cookie;</li>
 *   <li>everything else: the configured frontends, without cookies (unchanged since 1.6).</li>
 * </ul>
 */
@Configuration
public class WebConfig {

    static final String WILDCARD_MESSAGE = "CORS_ALLOWED_ORIGINS must list exact origins, e.g. "
            + "http://localhost:3000,https://www.exposphere.in. Wildcards (*) are not allowed.";
    static final List<String> EXPOSED = List.of(CorrelationIdFilter.HDR, "Retry-After", "X-Total-Elements",
            "X-Total-Pages", "X-Page", "X-Size");

    private final AppProperties props;

    public WebConfig(AppProperties props) {
        requireExactOrigins(props.getCors().getAllowedOrigins());
        requireExactOrigins(props.getCors().getAdminOrigins());
        this.props = props;
    }

    static void requireExactOrigins(List<String> origins) {
        if (origins.isEmpty() || origins.stream().anyMatch(origin -> origin.isBlank() || origin.contains("*"))) {
            throw new IllegalStateException(WILDCARD_MESSAGE);
        }
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        AppProperties.Cors cors = props.getCors();

        CorsConfiguration admin = new CorsConfiguration();
        admin.setAllowedOrigins(cors.getAdminOrigins().stream().map(String::trim).toList());
        admin.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        admin.setAllowedHeaders(List.of("*"));
        admin.setExposedHeaders(EXPOSED);
        admin.setAllowCredentials(true);

        CorsConfiguration open = new CorsConfiguration();
        open.setAllowedOrigins(cors.getAllowedOrigins().stream().map(String::trim).toList());
        open.setAllowedMethods(cors.getAllowedMethods());
        open.setAllowedHeaders(List.of("*"));
        open.setExposedHeaders(EXPOSED);
        open.setAllowCredentials(false);

        // First match wins: the admin paths are registered before the catch-all.
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/auth/**", admin);
        source.registerCorsConfiguration("/api/v1/admin/**", admin);
        source.registerCorsConfiguration("/**", open);
        return source;
    }
}
