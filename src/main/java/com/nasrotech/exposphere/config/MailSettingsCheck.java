package com.nasrotech.exposphere.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Stops startup with a clear message when real email sending is switched on (MAIL_ENABLED=true) but the mail server,
 * sender or internal recipients are missing (3.4). There are no default recipients: they come from the environment.
 */
@Configuration(proxyBeanMethods = false)
public class MailSettingsCheck {

    @Bean
    static BeanFactoryPostProcessor mailSettingsVerifier(Environment env) {
        return beanFactory -> verify(env);
    }

    static void verify(Environment env) {
        if (!env.getProperty("app.mail.enabled", Boolean.class, false)) {
            return;
        }
        List<String> missing = new ArrayList<>();
        if (blank(env.getProperty("spring.mail.host"))) {
            missing.add("MAIL_HOST");
        }
        if (blank(env.getProperty("app.mail.from"))) {
            missing.add("ENQUIRY_MAIL_FROM");
        }
        if (blank(env.getProperty("app.mail.notify-to"))) {
            missing.add("ENQUIRY_NOTIFY_TO");
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("MAIL_ENABLED=true but these settings are missing: "
                    + String.join(", ", missing) + ". Set them as environment variables or in .env (see README, Email).");
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
