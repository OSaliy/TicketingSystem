package com.ticketing.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.internet.MimeMessage;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Full business-flow integration test: real Postgres (Testcontainers),
 * real SMTP (GreenMail), real HTTP against a random port.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class AuthFlowIntegrationTest {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("token=([A-Za-z0-9_-]+)");

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @RegisterExtension
    static final GreenMailExtension GREEN_MAIL =
            new GreenMailExtension(ServerSetupTest.SMTP).withPerMethodLifecycle(false);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        // VM-based Docker (Rancher Desktop etc.) publishes localhost port
        // forwards asynchronously; retry instead of failing the first connect
        registry.add("spring.flyway.connect-retries", () -> "15");
        registry.add("spring.mail.host", () -> "127.0.0.1");
        registry.add("spring.mail.port", () -> ServerSetupTest.SMTP.getPort());
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void signupVerifyLoginLogoutFlow() throws Exception {
        String email = "alice@example.com";

        // signup creates an unverified user and sends the email
        ResponseEntity<String> signup = postJson("/api/auth/signup",
                """
                {"email":"  Alice@Example.com ","password":"secret-pass-1","displayName":"Alice"}
                """);
        assertThat(signup.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // unverified login is blocked
        ResponseEntity<String> earlyLogin = login(email, "secret-pass-1");
        assertThat(earlyLogin.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // protected endpoint without a session -> 401
        ResponseEntity<String> anonymousMe = rest.getForEntity("/api/auth/me", String.class);
        assertThat(anonymousMe.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        // verify with the token from the email
        String token = latestTokenFor(email);
        ResponseEntity<String> verify = rest.getForEntity("/api/auth/verify?token=" + token, String.class);
        assertThat(verify.getStatusCode()).isEqualTo(HttpStatus.OK);

        // token is single-use
        ResponseEntity<String> reuse = rest.getForEntity("/api/auth/verify?token=" + token, String.class);
        assertThat(reuse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // wrong password still rejected
        assertThat(login(email, "wrong-password").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        // verified login succeeds and sets a session cookie
        ResponseEntity<String> loginOk = login(email, "secret-pass-1");
        assertThat(loginOk.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(loginOk.getBody()).contains("alice@example.com");
        String cookie = loginOk.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(cookie).isNotNull();

        // session grants access to the protected endpoint
        ResponseEntity<String> me = getWithCookie("/api/auth/me", cookie);
        assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(me.getBody()).contains("alice@example.com");

        // logout invalidates the session
        HttpHeaders logoutHeaders = new HttpHeaders();
        logoutHeaders.add(HttpHeaders.COOKIE, cookie);
        ResponseEntity<String> logout = rest.exchange("/api/auth/logout", HttpMethod.POST,
                new HttpEntity<>(null, logoutHeaders), String.class);
        assertThat(logout.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(getWithCookie("/api/auth/me", cookie).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        String email = "bob@example.com";
        assertThat(postJson("/api/auth/signup",
                """
                {"email":"bob@example.com","password":"secret-pass-1","displayName":"Bob"}
                """).getStatusCode()).isEqualTo(HttpStatus.CREATED);

        String token = latestTokenFor(email);
        jdbc.update("""
                UPDATE email_verification_tokens
                SET expires_at = now() - interval '1 hour'
                WHERE user_id = (SELECT id FROM users WHERE email = ?)
                """, email);

        ResponseEntity<String> verify = rest.getForEntity("/api/auth/verify?token=" + token, String.class);
        assertThat(verify.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(verify.getBody()).contains("expired");

        // user stays unverified -> login still blocked
        assertThat(login(email, "secret-pass-1").getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void duplicateSignupIsRejected() {
        assertThat(postJson("/api/auth/signup",
                """
                {"email":"carol@example.com","password":"secret-pass-1","displayName":"Carol"}
                """).getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<String> duplicate = postJson("/api/auth/signup",
                """
                {"email":" CAROL@example.com ","password":"other-pass-22","displayName":"Carol 2"}
                """);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void resendInvalidatesPreviousToken() throws Exception {
        String email = "dave@example.com";
        assertThat(postJson("/api/auth/signup",
                """
                {"email":"dave@example.com","password":"secret-pass-1","displayName":"Dave"}
                """).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String firstToken = latestTokenFor(email);

        assertThat(postJson("/api/auth/resend",
                """
                {"email":"dave@example.com"}
                """).getStatusCode()).isEqualTo(HttpStatus.OK);
        String secondToken = latestTokenFor(email);
        assertThat(secondToken).isNotEqualTo(firstToken);

        // old token is gone, new one works
        assertThat(rest.getForEntity("/api/auth/verify?token=" + firstToken, String.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(rest.getForEntity("/api/auth/verify?token=" + secondToken, String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void errorResponsesUseUnifiedShape() {
        // business error (400) from a service
        ResponseEntity<String> badToken = rest.getForEntity("/api/auth/verify?token=bogus", String.class);
        assertThat(badToken.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badToken.getBody())
                .contains("\"status\":400")
                .contains("\"error\":\"Bad Request\"")
                .contains("\"message\":\"Invalid verification token\"")
                .contains("\"path\":\"/api/auth/verify\"")
                .contains("\"timestamp\"");

        // missing parameter -> same shape
        ResponseEntity<String> missingParam = rest.getForEntity("/api/auth/verify", String.class);
        assertThat(missingParam.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(missingParam.getBody()).contains("Missing required parameter 'token'");

        // validation error -> field detail in the message
        ResponseEntity<String> shortPassword = postJson("/api/auth/signup",
                """
                {"email":"shape@example.com","password":"short","displayName":"Shape"}
                """);
        assertThat(shortPassword.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(shortPassword.getBody()).contains("\"status\":400").contains("password:");

        // security 401 carries the same JSON shape
        ResponseEntity<String> unauthorized = rest.getForEntity("/api/tickets", String.class);
        assertThat(unauthorized.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(unauthorized.getBody())
                .contains("\"status\":401")
                .contains("\"message\":\"Authentication required\"")
                .contains("\"path\":\"/api/tickets\"");
    }

    @Test
    void shortPasswordIsRejected() {
        ResponseEntity<String> response = postJson("/api/auth/signup",
                """
                {"email":"eve@example.com","password":"short","displayName":"Eve"}
                """);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private ResponseEntity<String> postJson(String path, String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return rest.postForEntity(path, new HttpEntity<>(body, headers), String.class);
    }

    private ResponseEntity<String> login(String email, String password) {
        return postJson("/api/auth/login",
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
    }

    private ResponseEntity<String> getWithCookie(String path, String cookie) {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.COOKIE, cookie);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(null, headers), String.class);
    }

    /** Newest verification token addressed to the given recipient. */
    private String latestTokenFor(String email) throws Exception {
        GREEN_MAIL.waitForIncomingEmail(5000, 1);
        MimeMessage[] messages = GREEN_MAIL.getReceivedMessages();
        for (int i = messages.length - 1; i >= 0; i--) {
            String recipient = messages[i].getAllRecipients()[0].toString();
            if (recipient.equalsIgnoreCase(email)) {
                Matcher matcher = TOKEN_PATTERN.matcher(GreenMailUtil.getBody(messages[i]));
                assertThat(matcher.find()).as("verification link in email body").isTrue();
                return matcher.group(1);
            }
        }
        throw new AssertionError("No email received for " + email + ", got " + Map.of("count", messages.length));
    }
}
