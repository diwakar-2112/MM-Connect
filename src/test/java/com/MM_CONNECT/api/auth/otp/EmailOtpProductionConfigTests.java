package com.MM_CONNECT.api.auth.otp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.MM_CONNECT.api.auth.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;

class EmailOtpProductionConfigTests {

    private final ApplicationContextRunner productionContext = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withPropertyValues("spring.config.location=classpath:/application-prod.yml")
            .withUserConfiguration(EmailOtpConfig.class, EmailOtpController.class)
            .withBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class))
            .withBean(UserRepository.class, () -> mock(UserRepository.class));

    @Test
    void enablesEmailOtpUsingOnlyTheConfigurationPackagedInTheImage() {
        productionContext.withPropertyValues(
                "EMAIL_OTP_ENABLED=true",
                "EMAIL_OTP_SENDER=sender@example.test",
                "EMAIL_OTP_SMTP_PASSWORD=test-smtp-password",
                "EMAIL_OTP_HMAC_KEY=0123456789abcdef0123456789abcdef")
                .run(context -> {
                    assertThat(context).hasSingleBean(EmailOtpController.class);
                    assertThat(context).hasSingleBean(EmailOtpService.class);
                });
    }

    @Test
    void leavesEmailOtpDisabledWhenTurnedOff() {
        productionContext.withPropertyValues("EMAIL_OTP_ENABLED=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(EmailOtpController.class);
                    assertThat(context).doesNotHaveBean(EmailOtpService.class);
                });
    }
}
