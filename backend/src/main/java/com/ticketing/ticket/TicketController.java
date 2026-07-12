package com.ticketing.ticket;

import com.ticketing.ticket.TicketDtos.CreateTicketRequest;
import com.ticketing.ticket.TicketDtos.TicketResponse;
import com.ticketing.ticket.TicketDtos.UpdateTicketRequest;
import com.ticketing.user.User;
import com.ticketing.user.UserRepository;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;
    private final UserRepository users;

    public TicketController(TicketService ticketService, UserRepository users) {
        this.ticketService = ticketService;
        this.users = users;
    }

    @GetMapping
    public List<TicketResponse> list(
            @RequestParam(value = "teamId", required = false) UUID teamId,
            @RequestParam(value = "type", required = false) TicketType type,
            @RequestParam(value = "epicId", required = false) UUID epicId,
            @RequestParam(value = "q", required = false) String q) {
        return ticketService.list(teamId, type, epicId, q).stream().map(TicketResponse::from).toList();
    }

    @GetMapping("/{id}")
    public TicketResponse get(@PathVariable UUID id) {
        return TicketResponse.from(ticketService.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketResponse create(@Valid @RequestBody CreateTicketRequest request, Authentication authentication) {
        User currentUser = users.findByEmailIgnoreCase(authentication.getName()).orElse(null);
        return TicketResponse.from(ticketService.create(
                request.teamId(), request.type(), request.title(), request.body(), request.epicId(), currentUser));
    }

    @PatchMapping("/{id}")
    public TicketResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateTicketRequest request) {
        return TicketResponse.from(ticketService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        ticketService.delete(id);
    }
}
