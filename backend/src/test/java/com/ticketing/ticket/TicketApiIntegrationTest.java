package com.ticketing.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ticketing.comment.Comment;
import com.ticketing.comment.CommentRepository;
import com.ticketing.user.User;
import com.ticketing.user.UserRepository;
import java.util.List;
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
class TicketApiIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.connect-retries", () -> "15");
    }

    private static final String EMAIL = "ticket-admin@example.com";
    private static final String PASSWORD = "ticket-admin-pass-1";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private CommentRepository comments;

    private final ObjectMapper json = new ObjectMapper();

    private String sessionCookie;

    @BeforeEach
    void loginAsVerifiedUser() {
        if (users.findByEmailIgnoreCase(EMAIL).isEmpty()) {
            User user = new User(EMAIL, passwordEncoder.encode(PASSWORD), "Ticket Admin");
            user.setEmailVerified(true);
            users.save(user);
        }
        ResponseEntity<String> login = postJson("/api/auth/login",
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(EMAIL, PASSWORD), null);
        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);
        sessionCookie = login.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
    }

    @Test
    void createValidationIsServerSide() throws Exception {
        UUID teamId = createTeam("Validation Team");

        // blank title / blank body -> 400
        assertThat(createTicketRaw(teamId, "TASK", "   ", "body").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(createTicketRaw(teamId, "TASK", "Title", "   ").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // invalid enum type -> 400
        assertThat(createTicketRaw(teamId, "NONSENSE", "Title", "body").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // unknown team / unknown epic -> 404
        assertThat(createTicketRaw(UUID.randomUUID(), "TASK", "Title", "body").getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(postJson("/api/tickets",
                "{\"teamId\":\"%s\",\"type\":\"TASK\",\"title\":\"T\",\"body\":\"b\",\"epicId\":\"%s\"}"
                        .formatted(teamId, UUID.randomUUID()), sessionCookie).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        // invalid state on PATCH -> 400
        JsonNode ticket = createTicket(teamId, "TASK", "State ticket", "body", null);
        assertThat(patch(ticket.get("id").asText(), "{\"state\":\"NOT_A_STATE\"}").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        // valid state change works
        ResponseEntity<String> stateChange = patch(ticket.get("id").asText(), "{\"state\":\"IN_PROGRESS\"}");
        assertThat(stateChange.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json.readTree(stateChange.getBody()).get("state").asText()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void epicMustBelongToTicketTeam() throws Exception {
        UUID teamA = createTeam("Team A Rule");
        UUID teamB = createTeam("Team B Rule");
        UUID epicA = createEpic(teamA, "Epic A");
        UUID epicB = createEpic(teamB, "Epic B");

        // create with a foreign epic -> 400
        ResponseEntity<String> foreign = postJson("/api/tickets",
                "{\"teamId\":\"%s\",\"type\":\"BUG\",\"title\":\"T\",\"body\":\"b\",\"epicId\":\"%s\"}"
                        .formatted(teamA, epicB), sessionCookie);
        assertThat(foreign.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(foreign.getBody()).contains("different team");

        // create with own epic works
        JsonNode ticket = createTicket(teamA, "BUG", "Rule ticket", "body", epicA);
        String ticketId = ticket.get("id").asText();
        assertThat(ticket.get("epicId").asText()).isEqualTo(epicA.toString());

        // PATCH epic to another team's epic -> 400
        assertThat(patch(ticketId, "{\"epicId\":\"%s\"}".formatted(epicB)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // team change without epic in payload clears the epic
        ResponseEntity<String> moved = patch(ticketId, "{\"teamId\":\"%s\"}".formatted(teamB));
        assertThat(moved.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode movedTicket = json.readTree(moved.getBody());
        assertThat(movedTicket.get("teamId").asText()).isEqualTo(teamB.toString());
        assertThat(movedTicket.get("epicId").isNull()).isTrue();

        // team change with an epic of the new team replaces it
        ResponseEntity<String> movedBack = patch(ticketId,
                "{\"teamId\":\"%s\",\"epicId\":\"%s\"}".formatted(teamA, epicA));
        assertThat(movedBack.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode back = json.readTree(movedBack.getBody());
        assertThat(back.get("teamId").asText()).isEqualTo(teamA.toString());
        assertThat(back.get("epicId").asText()).isEqualTo(epicA.toString());

        // team change with an epic of the OLD team -> 400
        assertThat(patch(ticketId, "{\"teamId\":\"%s\",\"epicId\":\"%s\"}".formatted(teamB, epicA))
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // explicit null clears the epic without a team change
        ResponseEntity<String> cleared = patch(ticketId, "{\"epicId\":null}");
        assertThat(cleared.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json.readTree(cleared.getBody()).get("epicId").isNull()).isTrue();
    }

    @Test
    void modifiedAtAdvancesOnlyOnRealChange() throws Exception {
        UUID teamId = createTeam("ModifiedAt Team");
        JsonNode ticket = createTicket(teamId, "TASK", "Untouched", "body text", null);
        String id = ticket.get("id").asText();
        String updatedAt = ticket.get("updatedAt").asText();

        Thread.sleep(100);

        // no-op saves: empty patch and same-values patch
        ResponseEntity<String> emptyPatch = patch(id, "{}");
        assertThat(emptyPatch.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json.readTree(emptyPatch.getBody()).get("updatedAt").asText()).isEqualTo(updatedAt);

        ResponseEntity<String> samePatch = patch(id,
                "{\"title\":\"Untouched\",\"body\":\"body text\",\"type\":\"TASK\",\"state\":\"BACKLOG\"}");
        assertThat(samePatch.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json.readTree(samePatch.getBody()).get("updatedAt").asText()).isEqualTo(updatedAt);

        // real change advances it
        ResponseEntity<String> realChange = patch(id, "{\"title\":\"Touched\"}");
        assertThat(realChange.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json.readTree(realChange.getBody()).get("updatedAt").asText()).isNotEqualTo(updatedAt);
    }

    @Test
    void listFiltersAndSort() throws Exception {
        UUID teamId = createTeam("Filter Team");
        UUID epicId = createEpic(teamId, "Filter Epic");

        JsonNode bugInEpic = createTicket(teamId, "BUG", "Login page crash", "b", epicId);
        createTicket(teamId, "BUG", "Crash on save", "b", null);
        createTicket(teamId, "TASK", "Polish login form", "b", epicId);

        // type filter
        assertThat(titles("/api/tickets?teamId=" + teamId + "&type=BUG"))
                .containsExactlyInAnyOrder("Login page crash", "Crash on save");
        // epic filter
        assertThat(titles("/api/tickets?teamId=" + teamId + "&epicId=" + epicId))
                .containsExactlyInAnyOrder("Login page crash", "Polish login form");
        // q: case-insensitive substring on title
        assertThat(titles("/api/tickets?teamId=" + teamId + "&q=LOGIN"))
                .containsExactlyInAnyOrder("Login page crash", "Polish login form");
        // AND logic
        assertThat(titles("/api/tickets?teamId=" + teamId + "&type=BUG&epicId=" + epicId + "&q=crash"))
                .containsExactly("Login page crash");

        // sort: modified_at desc — touching the oldest puts it first
        Thread.sleep(100);
        patch(bugInEpic.get("id").asText(), "{\"body\":\"updated body\"}");
        assertThat(titles("/api/tickets?teamId=" + teamId).get(0)).isEqualTo("Login page crash");
    }

    @Test
    void getAndDeleteWithCommentCascade() throws Exception {
        UUID teamId = createTeam("Delete Team");
        JsonNode ticket = createTicket(teamId, "STORY", "To be deleted", "body", null);
        UUID ticketId = UUID.fromString(ticket.get("id").asText());

        // get returns all fields
        ResponseEntity<String> got = exchange(HttpMethod.GET, "/api/tickets/" + ticketId, null, sessionCookie);
        assertThat(got.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = json.readTree(got.getBody());
        assertThat(body.get("createdById").asText()).isNotBlank();
        assertThat(body.get("createdAt").asText()).isNotBlank();
        assertThat(body.get("updatedAt").asText()).isNotBlank();
        assertThat(body.get("state").asText()).isEqualTo("BACKLOG");

        // unknown -> 404
        assertThat(exchange(HttpMethod.GET, "/api/tickets/" + UUID.randomUUID(), null, sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // comment attached, then delete ticket -> comment gone (FK cascade)
        Ticket entity = tickets.findById(ticketId).orElseThrow();
        comments.save(new Comment(entity, null, "a comment"));
        assertThat(comments.findByTicketIdOrderByCreatedAtAsc(ticketId)).hasSize(1);

        assertThat(exchange(HttpMethod.DELETE, "/api/tickets/" + ticketId, null, sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(comments.findByTicketIdOrderByCreatedAtAsc(ticketId)).isEmpty();
        assertThat(exchange(HttpMethod.DELETE, "/api/tickets/" + ticketId, null, sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void ticketEndpointsRequireSession() {
        assertThat(exchange(HttpMethod.GET, "/api/tickets", null, null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // -------------------------------------------------------------- helpers

    private UUID createTeam(String name) throws Exception {
        ResponseEntity<String> response = postJson("/api/teams", "{\"name\":\"" + name + "\"}", sessionCookie);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(json.readTree(response.getBody()).get("id").asText());
    }

    private UUID createEpic(UUID teamId, String title) throws Exception {
        ResponseEntity<String> response = postJson("/api/epics",
                "{\"teamId\":\"%s\",\"title\":\"%s\"}".formatted(teamId, title), sessionCookie);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(json.readTree(response.getBody()).get("id").asText());
    }

    private JsonNode createTicket(UUID teamId, String type, String title, String body, UUID epicId)
            throws Exception {
        String epicPart = epicId == null ? "" : ",\"epicId\":\"%s\"".formatted(epicId);
        ResponseEntity<String> response = postJson("/api/tickets",
                "{\"teamId\":\"%s\",\"type\":\"%s\",\"title\":\"%s\",\"body\":\"%s\"%s}"
                        .formatted(teamId, type, title, body, epicPart), sessionCookie);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json.readTree(response.getBody());
    }

    private ResponseEntity<String> createTicketRaw(UUID teamId, String type, String title, String body) {
        return postJson("/api/tickets",
                "{\"teamId\":\"%s\",\"type\":\"%s\",\"title\":\"%s\",\"body\":\"%s\"}"
                        .formatted(teamId, type, title, body), sessionCookie);
    }

    private ResponseEntity<String> patch(String ticketId, String body) {
        return exchange(HttpMethod.PATCH, "/api/tickets/" + ticketId, body, sessionCookie);
    }

    private List<String> titles(String url) throws Exception {
        ResponseEntity<String> response = exchange(HttpMethod.GET, url, null, sessionCookie);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode array = json.readTree(response.getBody());
        return java.util.stream.StreamSupport.stream(array.spliterator(), false)
                .map(node -> node.get("title").asText())
                .toList();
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
