package com.nasrotech.exposphere.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** Sub-module 3.4: real sending needs complete settings (TC-3.4-08). */
class MailSettingsCheckTest {

    @Test // development: nothing required
    void mailOffNeedsNothing() {
        assertThatCode(() -> MailSettingsCheck.verify(new MockEnvironment())).doesNotThrowAnyException();
    }

    @Test // TC-3.4-08
    void mailOnWithoutSettingsStopsWithAClearMessage() {
        MockEnvironment env = new MockEnvironment().withProperty("app.mail.enabled", "true");
        assertThatThrownBy(() -> MailSettingsCheck.verify(env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MAIL_ENABLED=true")
                .hasMessageContaining("MAIL_HOST")
                .hasMessageContaining("ENQUIRY_MAIL_FROM")
                .hasMessageContaining("ENQUIRY_NOTIFY_TO");
    }

    @Test
    void mailOnWithCompleteSettingsPasses() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("app.mail.enabled", "true")
                .withProperty("spring.mail.host", "smtp.example.com")
                .withProperty("app.mail.from", "no-reply@example.com")
                .withProperty("app.mail.notify-to", "team@example.com");
        assertThatCode(() -> MailSettingsCheck.verify(env)).doesNotThrowAnyException();
    }
}
