package com.nasrotech.exposphere.config;

import com.nasrotech.exposphere.utils.EnquiryReferenceGenerator;
import java.security.SecureRandom;
import java.time.Clock;
import org.modelmapper.ModelMapper;
import org.modelmapper.convention.MatchingStrategies;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AppProperties.class)
public class AppConfig {

    /**
     * Shared entity-to-DTO mapper. STRICT matching: only properties with identical names are mapped.
     * Keep this bean generic; register entity-specific typeMaps next to the feature that needs them.
     */
    @Bean
    public ModelMapper modelMapper() {
        ModelMapper modelMapper = new ModelMapper();
        modelMapper.getConfiguration()
                .setFieldMatchingEnabled(false)
                .setMatchingStrategy(MatchingStrategies.STRICT);
        return modelMapper;
    }

    /** System clock in UTC; replaced in tests that need a fixed time. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public EnquiryReferenceGenerator enquiryReferenceGenerator(Clock clock) {
        return new EnquiryReferenceGenerator(clock, new SecureRandom());
    }
}
