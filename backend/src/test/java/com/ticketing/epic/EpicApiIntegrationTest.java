package com.ticketing.epic;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ticketing.ticket.Ticket;
import com.ticketing.ticket.TicketRepository;
import com.ticketing.ticket.TicketType;
import com.ticketing.team.TeamRepository;
import com.ticketing.user.User;
import com.ticketing.user.UserRepository;
import java.time.Instant;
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
class EpicApiIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.connect-retries", () -> "15");
    }

    private static final String EMAIL = "epic-admin@example.com";
    private static final String PASSWORD = "epic-admin-pass-1";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TeamRepository teams;

    @Autowired
    private TicketRepository tickets;

    private final ObjectMapper json = new ObjectMapper();

    private String sessionCookie;

    @BeforeEach
    void loginAsVerifiedUser() {
        if (users.findByEmailIgnoreCase(EMAIL).isEmpty()) {
            User user = new User(EMAIL, passwordEncoder.encode(PASSWORD), "Epic Admin");
            user.setEmailVerified(true);
            users.save(user);
        }
        ResponseEntity<String> login = postJson("/api/auth/login",
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(EMAIL, PASSWORD), null);
        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);
        sessionCookie = login.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
    }

    @Test
    void epicCrudFlow() throws Exception {
        UUID teamId = createTeam("Epic Flow Team");
        UUID otherTeamId = createTeam("Epic Other Team");

        // create
        ResponseEntity<String> created = postJson("/api/epics",
                "{\"teamId\":\"%s\",\"title\":\"  Payments Revamp \",\"description\":\"Big one\"}"
                        .formatted(teamId), sessionCookie);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode epic = json.readTree(created.getBody());
        assertThat(epic.get("title").asText()).isEqualTo("Payments Revamp"); // trimmed
        assertThat(epic.get("teamId").asText()).isEqualTo(teamId.toString());
        assertThat(epic.get("createdById").asText()).isNotBlank();
        UUID epicId = UUID.fromString(epic.get("id").asText());
        Instant updatedAtAfterCreate = Instant.parse(epic.get("updatedAt").asText());

        // blank title -> 400
        assertThat(postJson("/api/epics",
                "{\"teamId\":\"%s\",\"title\":\"   \"}".formatted(teamId), sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // unknown team -> 404
        assertThat(postJson("/api/epics",
                "{\"teamId\":\"%s\",\"title\":\"Orphan\"}".formatted(UUID.randomUUID()), sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // list by team
        ResponseEntity<String> list = exchange(HttpMethod.GET, "/api/epics?teamId=" + teamId, null, sessionCookie);
        assertThat(list.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(list.getBody()).contains("Payments Revamp");
        // other team's list is empty
        assertThat(exchange(HttpMethod.GET, "/api/epics?teamId=" + otherTeamId, null, sessionCookie)
                .getBody()).isEqualTo("[]");

        // edit title+description; teamId in the payload must be ignored
        Thread.sleep(50);
        ResponseEntity<String> updated = exchange(HttpMethod.PATCH, "/api/epics/" + epicId,
                "{\"title\":\"Payments V2\",\"description\":\"Updated\",\"teamId\":\"%s\"}"
                        .formatted(otherTeamId), sessionCookie);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode updatedEpic = json.readTree(updated.getBody());
        assertThat(updatedEpic.get("title").asText()).isEqualTo("Payments V2");
        assertThat(updatedEpic.get("description").asText()).isEqualTo("Updated");
        // team unchanged — an epic's team is immutable
        assertThat(updatedEpic.get("teamId").asText()).isEqualTo(teamId.toString());
        assertThat(Instant.parse(updatedEpic.get("updatedAt").asText())).isAfter(updatedAtAfterCreate);

        // delete with a ticket -> 409 with a clear message
        Epic entity = epicEntity(epicId);
        Ticket ticket = tickets.save(new Ticket(entity.getTeam(), "T1", TicketType.TASK, null));
        ticket.setEpic(entity);
        ticket = tickets.save(ticket);
        ResponseEntity<String> deleteWithTicket =
                exchange(HttpMethod.DELETE, "/api/epics/" + epicId, null, sessionCookie);
        assertThat(deleteWithTicket.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(deleteWithTicket.getBody()).contains("tickets");

        // after removing the ticket the delete goes through
        tickets.delete(ticket);
        assertThat(exchange(HttpMethod.DELETE, "/api/epics/" + epicId, null, sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(exchange(HttpMethod.DELETE, "/api/epics/" + epicId, null, sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void epicEndpointsRequireSession() {
        assertThat(exchange(HttpMethod.GET, "/api/epics?teamId=" + UUID.randomUUID(), null, null)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(postJson("/api/epics", "{\"teamId\":\"%s\",\"title\":\"Nope\"}".formatted(UUID.randomUUID()), null)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Autowired
    private EpicRepository epics;

    private Epic epicEntity(UUID id) {
        return epics.findById(id).orElseThrow();
    }

    private UUID createTeam(String name) throws Exception {
        ResponseEntity<String> response = postJson("/api/teams", "{\"name\":\"" + name + "\"}", sessionCookie);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(json.readTree(response.getBody()).get("id").asText());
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
