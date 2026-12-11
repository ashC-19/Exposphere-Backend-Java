package com.nasrotech.exposphere.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import lombok.RequiredArgsConstructor;

/**
 * API metadata comes from {@code app.openapi.*}; nothing here is application-specific.
 * All controllers are documented automatically and grouped by their {@code @Tag}.
 */
@Configuration
@RequiredArgsConstructor
public class OpenApiConfig {

    private final AppProperties props;

    @Bean
    public OpenAPI apiInfo() {
        AppProperties.OpenApi cfg = props.getOpenapi();

        Info info = new Info()
                .title(cfg.getTitle())
                .description(cfg.getDescription())
                .version(cfg.getVersion());

        if (StringUtils.hasText(cfg.getContactName()) || StringUtils.hasText(cfg.getContactEmail())) {
            info.contact(new Contact().name(cfg.getContactName()).email(cfg.getContactEmail()));
        }

        OpenAPI openApi = new OpenAPI().info(info);
        if (StringUtils.hasText(cfg.getServerUrl())) {
            openApi.servers(List.of(new Server().url(cfg.getServerUrl())));
        }
        return openApi;
    }
}
