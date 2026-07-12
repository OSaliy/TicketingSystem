package com.ticketing.comment;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ticketing.user.User;
import com.ticketing.user.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class CommentApiIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.connect-retries", () -> "15");
    }

    private static final String EMAIL = "commenter@example.com";
    private static final String PASSWORD = "commenter-pass-1";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper json = new ObjectMapper();

    private String sessionCookie;

    @BeforeEach
    void loginAsVerifiedUser() {
        if (users.findByEmailIgnoreCase(EMAIL).isEmpty()) {
            User user = new User(EMAIL, passwordEncoder.encode(PASSWORD), "Comm Enter");
            user.setEmailVerified(true);
            users.save(user);
        }
        ResponseEntity<String> login = postJson("/api/auth/login",
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(EMAIL, PASSWORD), null);
        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);
        sessionCookie = login.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
    }

    @Test
    void commentFlow() throws Exception {
        UUID ticketId = createTicket("Comment Flow Team");

        // add a comment: 201, author and time present
        ResponseEntity<String> created = postJson("/api/tickets/" + ticketId + "/comments",
                "{\"body\":\"  First!  \"}", sessionCookie);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode comment = json.readTree(created.getBody());
        assertThat(comment.get("body").asText()).isEqualTo("First!"); // trimmed
        assertThat(comment.get("authorName").asText()).isEqualTo("Comm Enter");
        assertThat(comment.hasNonNull("authorId")).isTrue();
        assertThat(comment.hasNonNull("createdAt")).isTrue();

        // blank body -> 400; unknown ticket -> 404
        assertThat(postJson("/api/tickets/" + ticketId + "/comments", "{\"body\":\"   \"}", sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(postJson("/api/tickets/" + UUID.randomUUID() + "/comments", "{\"body\":\"x\"}", sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // list is chronological, oldest first
        Thread.sleep(20);
        postJson("/api/tickets/" + ticketId + "/comments", "{\"body\":\"Second\"}", sessionCookie);
        Thread.sleep(20);
        postJson("/api/tickets/" + ticketId + "/comments", "{\"body\":\"Third\"}", sessionCookie);

        ResponseEntity<String> list = exchange(HttpMethod.GET,
                "/api/tickets/" + ticketId + "/comments", null, sessionCookie);
        assertThat(list.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode array = json.readTree(list.getBody());
        assertThat(array).hasSize(3);
        assertThat(array.get(0).get("body").asText()).isEqualTo("First!");
        assertThat(array.get(1).get("body").asText()).isEqualTo("Second");
        assertThat(array.get(2).get("body").asText()).isEqualTo("Third");
    }

    @Test
    void addingCommentDoesNotAdvanceTicketModifiedAt() throws Exception {
        UUID ticketId = createTicket("No Bubble Team");
        String updatedAtBefore = ticketUpdatedAt(ticketId);

        Thread.sleep(100);
        assertThat(postJson("/api/tickets/" + ticketId + "/comments", "{\"body\":\"no bubbling\"}", sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);

        assertThat(ticketUpdatedAt(ticketId)).isEqualTo(updatedAtBefore);
    }

    @Test
    void commentEndpointsRequireSession() {
        assertThat(exchange(HttpMethod.GET, "/api/tickets/" + UUID.randomUUID() + "/comments", null, null)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(postJson("/api/tickets/" + UUID.randomUUID() + "/comments", "{\"body\":\"x\"}", null)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // -------------------------------------------------------------- helpers

    private UUID createTicket(String teamName) throws Exception {
        ResponseEntity<String> team = postJson("/api/teams", "{\"name\":\"" + teamName + "\"}", sessionCookie);
        assertThat(team.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID teamId = UUID.fromString(json.readTree(team.getBody()).get("id").asText());
        ResponseEntity<String> ticket = postJson("/api/tickets",
                "{\"teamId\":\"%s\",\"type\":\"TASK\",\"title\":\"Host ticket\",\"body\":\"b\"}"
                        .formatted(teamId), sessionCookie);
        assertThat(ticket.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(json.readTree(ticket.getBody()).get("id").asText());
    }

    private String ticketUpdatedAt(UUID ticketId) throws Exception {
        ResponseEntity<String> response = exchange(HttpMethod.GET, "/api/tickets/" + ticketId, null, sessionCookie);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return json.readTree(response.getBody()).get("updatedAt").asText();
    }

    private ResponseEntity<String> postJson(String path, String body, String cookie) {
        return exchange(HttpMethod.POST, path, body, cookie);
    }

    private ResponseEntity<String> exchange(HttpMethod method, String path, String body, String cookie) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (cookie != null) {
            headers.add(HttpHeaders.COOKIE, cookie);
        }
        return rest.exchange(path, method, new HttpEntity<>(body, headers), String.class);
    }
}
