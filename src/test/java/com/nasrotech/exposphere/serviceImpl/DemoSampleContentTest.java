package com.nasrotech.exposphere.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nasrotech.exposphere.config.AppProperties;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

/** TC-D2-06: the free-plan demo's start-up step runs only when switched on, only for the web application, never fatally. */
@ExtendWith(OutputCaptureExtension.class)
class DemoSampleContentTest {

    private final DevContentSeeder seeder = mock(DevContentSeeder.class);

    private DemoSampleContent loader(boolean on) {
        AppProperties props = new AppProperties();
        props.getContent().setDemoSampleContent(on);
        props.getContent().setSeedFolder("dev-seed");
        return new DemoSampleContent(seeder, props);
    }

    private static ApplicationReadyEvent ready(ConfigurableApplicationContext context) {
        return new ApplicationReadyEvent(new SpringApplication(), new String[0], context, Duration.ZERO);
    }

    @Test
    void doesNothingWhenSwitchedOff() throws Exception {
        loader(false).onReady(ready(mock(ServletWebServerApplicationContext.class)));
        verify(seeder, never()).ensureSampleContent(any());
    }

    @Test
    void runsForTheWebApplicationWhenSwitchedOn(CapturedOutput output) throws Exception {
        when(seeder.ensureSampleContent(Path.of("dev-seed"))).thenReturn("Sample content present: 3 missing sample photos restored.");
        loader(true).onReady(ready(mock(ServletWebServerApplicationContext.class)));
        verify(seeder).ensureSampleContent(Path.of("dev-seed"));
        assertThat(output).contains("Sample content present: 3 missing sample photos restored.");
    }

    @Test
    void neverRunsForCommands() throws Exception {
        loader(true).onReady(ready(mock(ConfigurableApplicationContext.class)));
        verify(seeder, never()).ensureSampleContent(any());
    }

    @Test
    void aFailureIsLoggedAndStartUpContinues(CapturedOutput output) throws Exception {
        when(seeder.ensureSampleContent(any())).thenThrow(new IllegalStateException("Refusing to seed other"));
        loader(true).onReady(ready(mock(ServletWebServerApplicationContext.class)));
        assertThat(output).contains("Sample content not ready: Refusing to seed other");
    }
}
