package com.MM_CONNECT.api.auth.otp;

import com.MM_CONNECT.api.auth.UserRepository;
import java.time.Clock;
import java.util.Properties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "auth.email-otp.enabled", havingValue = "true")
class EmailOtpConfig {
    @Bean
    EmailOtpStore emailOtpStore(JdbcTemplate jdbc, @Value("${auth.email-otp.daily-send-limit:100}") int limit) {
        return new EmailOtpStore(jdbc, limit);
    }

    @Bean
    EmailOtpService emailOtpService(EmailOtpStore store, UserRepository users, EmailOtpService.Mailer mailer,
                                    @Value("${auth.email-otp.hmac-key}") String hmacKey) {
        return new EmailOtpService(store, new EmailOtpIdentity(users), mailer, Clock.systemUTC(), hmacKey);
    }

    @Bean
    EmailOtpService.Mailer emailOtpMailer(@Value("${auth.email-otp.sender}") String sender,
                                         @Value("${auth.email-otp.smtp-password}") String password) {
        if (sender.isBlank() || password.isBlank()) {
            throw new IllegalArgumentException("Email OTP requires a sender address and SMTP app password");
        }
        var smtp = new JavaMailSenderImpl();
        smtp.setHost("smtp.gmail.com");
        smtp.setPort(587);
        smtp.setUsername(sender);
        smtp.setPassword(password);

        var props = new Properties();
        props.setProperty("mail.smtp.auth", "true");
        props.setProperty("mail.smtp.starttls.enable", "true");
        props.setProperty("mail.smtp.starttls.required", "true");
        props.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        props.setProperty("mail.smtp.connectiontimeout", "5000");
        props.setProperty("mail.smtp.timeout", "5000");
        props.setProperty("mail.smtp.writetimeout", "5000");
        smtp.setJavaMailProperties(props);

        return (recipient, code, purpose) -> {
            var message = new SimpleMailMessage();
            message.setFrom(sender);
            message.setTo(recipient);
            String subject = "Your MM-CONNECT " + purpose.label() + " code";
            message.setSubject(subject);
            message.setText(subject + " is " + code + ".\n\n"
                    + "This code expires in " + (EmailOtpStore.VALID_SECONDS / 60) + " minutes.\n"
                    + "If you did not request this code, you can ignore this email.");
            smtp.send(message);
        };
    }
}
