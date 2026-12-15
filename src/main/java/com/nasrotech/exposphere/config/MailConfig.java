package com.nasrotech.exposphere.config;

import com.nasrotech.exposphere.repositories.EnquiryRepository;
import com.nasrotech.exposphere.service.EnquiryMailer;
import com.nasrotech.exposphere.service.EnquiryNotificationService;
import com.nasrotech.exposphere.serviceImpl.EnquiryNotificationServiceImpl;
import com.nasrotech.exposphere.serviceImpl.LoggingEnquiryMailer;
import com.nasrotech.exposphere.serviceImpl.SmtpEnquiryMailer;
import com.nasrotech.exposphere.utils.EnquiryEmailComposer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;
import java.util.Set;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.EnableAsync;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * Enquiry emails (3.4). MAIL_ENABLED=false (default, development): emails are only logged by reference.
 * MAIL_ENABLED=true: sent over SMTP; MailSettingsCheck stops startup when a needed setting is missing.
 * Emails run on Spring Boot's background task executor (@Async), carrying the request's correlation id.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class MailConfig {

    /** Templates in src/main/resources/templates/email: *.html escaped HTML, *.txt plain text. */
    public static ITemplateEngine emailTemplateEngine() {
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.addTemplateResolver(resolver(TemplateMode.HTML, "*.html", 1));
        engine.addTemplateResolver(resolver(TemplateMode.TEXT, "*.txt", 2));
        return engine;
    }

    private static ClassLoaderTemplateResolver resolver(TemplateMode mode, String pattern, int order) {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/email/");
        resolver.setTemplateMode(mode);
        resolver.setResolvablePatterns(Set.of(pattern));
        resolver.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resolver.setCheckExistence(true);
        resolver.setCacheable(true);
        resolver.setOrder(order);
        return resolver;
    }

    @Bean
    EnquiryEmailComposer enquiryEmailComposer() {
        return new EnquiryEmailComposer(emailTemplateEngine());
    }

    @Bean
    EnquiryMailer enquiryMailer(AppProperties props, ObjectProvider<JavaMailSender> sender) {
        if (props.getMail().isEnabled()) {
            return new SmtpEnquiryMailer(sender.getObject(), props.getMail().getFrom());
        }
        return new LoggingEnquiryMailer();
    }

    @Bean
    EnquiryNotificationService enquiryNotificationService(EnquiryMailer mailer, EnquiryEmailComposer composer,
            EnquiryRepository repository, AppProperties props, Clock clock) {
        return new EnquiryNotificationServiceImpl(mailer, composer, repository, props, clock);
    }

    /** Copies the logging context (correlation id, R-9) to background tasks. */
    @Bean
    TaskDecorator mdcTaskDecorator() {
        return task -> {
            Map<String, String> context = MDC.getCopyOfContextMap();
            return () -> {
                Map<String, String> previous = MDC.getCopyOfContextMap();
                if (context == null) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(context);
                }
                try {
                    task.run();
                } finally {
                    if (previous == null) {
                        MDC.clear();
                    } else {
                        MDC.setContextMap(previous);
                    }
                }
            };
        };
    }
}
