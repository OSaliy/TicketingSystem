package com.ticketing.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final JavaMailSender mailSender;
    private final String baseUrl;
    private final String mailFrom;

    public MailService(JavaMailSender mailSender,
                       @Value("${app.base-url}") String baseUrl,
                       @Value("${app.mail-from}") String mailFrom) {
        this.mailSender = mailSender;
        this.baseUrl = baseUrl;
        this.mailFrom = mailFrom;
    }

    /**
     * Failure to send is logged but never fails the calling flow —
     * the user can always request a resend.
     */
    public void sendVerificationEmail(String to, String rawToken, int ttlHours) {
        String link = baseUrl + "/verify?token=" + rawToken;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(to);
        message.setSubject("Verify your email — Ticketing System");
        message.setText("""
                Welcome to Ticketing System!

                Please verify your email address by opening the link below:

                %s

                The link expires in %d hours. If you did not sign up, ignore this email.
                """.formatted(link, ttlHours));
        try {
            mailSender.send(message);
            log.info("Verification email sent to {}", to);
        } catch (MailException e) {
            log.error("Failed to send verification email to {}: {}", to, e.getMessage());
        }
    }
}
