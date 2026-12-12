package com.nasrotech.exposphere.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Stops startup with a clear message when the PostgreSQL password is missing or empty. Without this check
 * Spring Boot would send the literal text "${DB_PASSWORD}" and PostgreSQL would answer with a misleading
 * "password authentication failed". Runs before any bean (including the datasource) is created.
 */
@Configuration(proxyBeanMethods = false)
public class DatabaseSettingsCheck {

    static final String MESSAGE = "DB_PASSWORD is not set. Copy .env.example to .env in the backend folder and fill in"
            + " DB_PASSWORD, or set it as an environment variable (see README, Local PostgreSQL).";

    @Bean
    static BeanFactoryPostProcessor databasePasswordCheck(Environment env) {
        return beanFactory -> verify(env);
    }

    static void verify(Environment env) {
        String password;
        try {
            password = env.getProperty("spring.datasource.password");
        } catch (IllegalArgumentException unresolvedPlaceholder) {
            throw new IllegalStateException(MESSAGE);
        }
        if (password != null && password.contains("${")) {
            throw new IllegalStateException(MESSAGE);
        }
        // An empty password is only acceptable for the in-memory H2 database of the "local" profile.
        String url = env.getProperty("spring.datasource.url", "");
        if (url.startsWith("jdbc:postgresql:") && (password == null || password.isBlank())) {
            throw new IllegalStateException(MESSAGE);
        }
    }
}
