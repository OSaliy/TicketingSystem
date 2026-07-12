package com.ticketing.auth;

import com.ticketing.user.EmailVerificationToken;
import com.ticketing.user.EmailVerificationTokenRepository;
import com.ticketing.user.User;
import com.ticketing.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final EmailVerificationTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;
    private final int tokenTtlHours;

    public AuthService(UserRepository users,
                       EmailVerificationTokenRepository tokens,
                       PasswordEncoder passwordEncoder,
                       MailService mailService,
                       @Value("${app.verification-token-ttl-hours}") int tokenTtlHours) {
        this.users = users;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
        this.tokenTtlHours = tokenTtlHours;
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public User signup(String rawEmail, String password, String displayName) {
        String email = normalizeEmail(rawEmail);
        if (email == null || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid email address");
        }
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
        User user = new User(email, passwordEncoder.encode(password), displayName.trim());
        try {
            user = users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Lost the race against a concurrent signup with the same email
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
        issueVerificationToken(user);
        return user;
    }

    /**
     * Silently does nothing for unknown or already-verified emails so the
     * endpoint can't be used to probe which accounts exist.
     */
    @Transactional
    public void resendVerification(String rawEmail) {
        users.findByEmailIgnoreCase(normalizeEmail(rawEmail))
                .filter(user -> !user.isEmailVerified())
                .ifPresent(this::issueVerificationToken);
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        EmailVerificationToken token = tokens.findByTokenHash(sha256Hex(rawToken))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid verification token"));
        if (token.isUsed()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Verification token has already been used");
        }
        Instant now = Instant.now();
        if (token.isExpired(now)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Verification token has expired");
        }
        token.setUsedAt(now);
        token.getUser().setEmailVerified(true);
    }

    /**
     * Single active token per user: issuing a new one deletes all previous
     * tokens. Only the SHA-256 hash is stored; the raw value goes into the
     * email link.
     */
    private void issueVerificationToken(User user) {
        tokens.deleteByUserId(user.getId());
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = Instant.now().plus(tokenTtlHours, ChronoUnit.HOURS);
        tokens.save(new EmailVerificationToken(user, sha256Hex(rawToken), expiresAt));
        mailService.sendVerificationEmail(user.getEmail(), rawToken, tokenTtlHours);
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
