package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.config.AppProperties;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.context.WebServerApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Hosted demo on a host without a persistent disk (Render free plan, DEMO_SAMPLE_CONTENT=true): once the web application
 * has started, makes sure the sample content and its photos are there (see {@link DevContentSeeder#ensureSampleContent}).
 * Never runs for commands such as create-admin, and never stops the application: the outcome is only logged.
 */
@Component
public class DemoSampleContent {

    private static final Logger log = LoggerFactory.getLogger(DemoSampleContent.class);

    private final DevContentSeeder seeder;
    private final AppProperties props;

    public DemoSampleContent(DevContentSeeder seeder, AppProperties props) {
        this.seeder = seeder;
        this.props = props;
    }

    @EventListener
    public void onReady(ApplicationReadyEvent event) {
        if (!props.getContent().isDemoSampleContent()
                || !(event.getApplicationContext() instanceof WebServerApplicationContext)) {
            return;
        }
        try {
            log.info(seeder.ensureSampleContent(Path.of(props.getContent().getSeedFolder())));
        } catch (Exception e) {
            log.warn("Sample content not ready: {}", e.getMessage());
        }
    }
}
