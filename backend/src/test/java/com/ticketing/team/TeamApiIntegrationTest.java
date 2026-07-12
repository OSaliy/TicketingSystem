package com.ticketing.team;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ticketing.epic.Epic;
import com.ticketing.epic.EpicRepository;
import com.ticketing.ticket.Ticket;
import com.ticketing.ticket.TicketRepository;
import com.ticketing.ticket.TicketType;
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
class TeamApiIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.connect-retries", () -> "15");
    }

    private static final String EMAIL = "team-admin@example.com";
    private static final String PASSWORD = "team-admin-pass-1";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EpicRepository epics;

    @Autowired
    private TicketRepository tickets;

    private final ObjectMapper json = new ObjectMapper();

    private String sessionCookie;

    @BeforeEach
    void loginAsVerifiedUser() {
        if (users.findByEmailIgnoreCase(EMAIL).isEmpty()) {
            User user = new User(EMAIL, passwordEncoder.encode(PASSWORD), "Team Admin");
            user.setEmailVerified(true);
            users.save(user);
        }
        ResponseEntity<String> login = postJson("/api/auth/login",
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(EMAIL, PASSWORD), null);
        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);
        sessionCookie = login.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
    }

    @Test
    void teamCrudFlow() throws Exception {
        // create
        ResponseEntity<String> created = postJson("/api/teams",
                "{\"name\":\"  Platform Team \",\"description\":\"Owns the platform\"}", sessionCookie);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode team = json.readTree(created.getBody());
        assertThat(team.get("name").asText()).isEqualTo("Platform Team"); // trimmed
        UUID teamId = UUID.fromString(team.get("id").asText());
        Instant updatedAtAfterCreate = Instant.parse(team.get("updatedAt").asText());

        // list contains it
        ResponseEntity<String> list = exchange(HttpMethod.GET, "/api/teams", null, sessionCookie);
        assertThat(list.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(list.getBody()).contains("Platform Team");

        // duplicate name (case/whitespace-insensitive) -> 409
        assertThat(postJson("/api/teams", "{\"name\":\" platform TEAM \"}", sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // blank name -> 400
        assertThat(postJson("/api/teams", "{\"name\":\"   \"}", sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // rename updates name and updated_at
        Thread.sleep(50);
        ResponseEntity<String> renamed = exchange(HttpMethod.PATCH, "/api/teams/" + teamId,
                "{\"name\":\"Core Platform\"}", sessionCookie);
        assertThat(renamed.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode renamedTeam = json.readTree(renamed.getBody());
        assertThat(renamedTeam.get("name").asText()).isEqualTo("Core Platform");
        assertThat(Instant.parse(renamedTeam.get("updatedAt").asText())).isAfter(updatedAtAfterCreate);

        // case-only rename of own name is allowed
        assertThat(exchange(HttpMethod.PATCH, "/api/teams/" + teamId,
                "{\"name\":\"CORE platform\"}", sessionCookie).getStatusCode()).isEqualTo(HttpStatus.OK);

        // rename to another team's name -> 409
        ResponseEntity<String> other = postJson("/api/teams", "{\"name\":\"Design Team\"}", sessionCookie);
        UUID otherId = UUID.fromString(json.readTree(other.getBody()).get("id").asText());
        assertThat(exchange(HttpMethod.PATCH, "/api/teams/" + otherId,
                "{\"name\":\"core PLATFORM\"}", sessionCookie).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // delete team with an epic -> 409 with a clear message
        Team entity = teamEntity(teamId);
        Epic epic = epics.save(new Epic(entity, "Epic 1", null, null));
        ResponseEntity<String> deleteWithEpic = exchange(HttpMethod.DELETE, "/api/teams/" + teamId, null, sessionCookie);
        assertThat(deleteWithEpic.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(deleteWithEpic.getBody()).contains("epics or tickets");

        // delete team with a ticket only -> still 409
        epics.delete(epic);
        Ticket ticket = tickets.save(new Ticket(entity, "Ticket 1", TicketType.TASK, null));
        assertThat(exchange(HttpMethod.DELETE, "/api/teams/" + teamId, null, sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // empty team deletes fine
        tickets.delete(ticket);
        assertThat(exchange(HttpMethod.DELETE, "/api/teams/" + teamId, null, sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(exchange(HttpMethod.GET, "/api/teams", null, sessionCookie).getBody())
                .doesNotContain("CORE platform");

        // deleting again -> 404
        assertThat(exchange(HttpMethod.DELETE, "/api/teams/" + teamId, null, sessionCookie)
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void teamEndpointsRequireSession() {
        assertThat(exchange(HttpMethod.GET, "/api/teams", null, null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(postJson("/api/teams", "{\"name\":\"Nope\"}", null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Autowired
    private TeamRepository teamRepository;

    private Team teamEntity(UUID id) {
        return teamRepository.findById(id).orElseThrow();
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
