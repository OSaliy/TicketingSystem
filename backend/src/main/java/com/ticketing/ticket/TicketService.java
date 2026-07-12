package com.ticketing.ticket;

import com.ticketing.epic.Epic;
import com.ticketing.epic.EpicRepository;
import com.ticketing.team.Team;
import com.ticketing.team.TeamRepository;
import com.ticketing.ticket.TicketDtos.UpdateTicketRequest;
import com.ticketing.user.User;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TicketService {

    private final TicketRepository tickets;
    private final TeamRepository teams;
    private final EpicRepository epics;

    public TicketService(TicketRepository tickets, TeamRepository teams, EpicRepository epics) {
        this.tickets = tickets;
        this.teams = teams;
        this.epics = epics;
    }

    @Transactional(readOnly = true)
    public Ticket get(UUID id) {
        return tickets.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));
    }

    /** All filters combine with AND; missing filters are ignored. */
    @Transactional(readOnly = true)
    public List<Ticket> list(UUID teamId, TicketType type, UUID epicId, String q) {
        Specification<Ticket> spec = (root, query, cb) -> cb.conjunction();
        if (teamId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("team").get("id"), teamId));
        }
        if (type != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("type"), type));
        }
        if (epicId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("epic").get("id"), epicId));
        }
        if (q != null && !q.trim().isEmpty()) {
            String needle = "%" + escapeLike(q.trim().toLowerCase(Locale.ROOT)) + "%";
            spec = spec.and((root, query, cb) -> cb.like(cb.lower(root.get("title")), needle, '\\'));
        }
        return tickets.findAll(spec, Sort.by(Sort.Direction.DESC, "updatedAt"));
    }

    @Transactional
    public Ticket create(UUID teamId, TicketType type, String title, String body, UUID epicId, User createdBy) {
        Team team = teams.findById(teamId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"));
        Ticket ticket = new Ticket(team, title.trim(), type, createdBy);
        ticket.setDescription(body.trim());
        if (epicId != null) {
            ticket.setEpic(epicInTeam(epicId, teamId));
        }
        return tickets.save(ticket);
    }

    /**
     * Partial update; Hibernate dirty checking guarantees updated_at only
     * advances when something actually changed. Changing the team clears
     * the epic unless the payload also assigns one that belongs to the
     * new team.
     */
    @Transactional
    public Ticket update(UUID id, UpdateTicketRequest request) {
        Ticket ticket = get(id);

        boolean teamChanged = false;
        UUID targetTeamId = ticket.getTeam().getId();
        if (request.teamId() != null && !request.teamId().equals(targetTeamId)) {
            Team newTeam = teams.findById(request.teamId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"));
            ticket.setTeam(newTeam);
            targetTeamId = newTeam.getId();
            teamChanged = true;
        }

        if (request.epicId() != null) {
            // field present in the payload: null clears, value replaces
            ticket.setEpic(request.epicId().isEmpty() ? null : epicInTeam(request.epicId().get(), targetTeamId));
        } else if (teamChanged && ticket.getEpic() != null) {
            // team moved and no epic supplied: the old team's epic can't stay
            ticket.setEpic(null);
        }

        if (request.title() != null) {
            ticket.setTitle(requireNonBlank(request.title(), "title"));
        }
        if (request.body() != null) {
            ticket.setDescription(requireNonBlank(request.body(), "body"));
        }
        if (request.type() != null) {
            ticket.setType(request.type());
        }
        if (request.state() != null) {
            ticket.setState(request.state());
        }
        return ticket;
    }

    /** Comments are removed by the ON DELETE CASCADE foreign key. */
    @Transactional
    public void delete(UUID id) {
        tickets.delete(get(id));
    }

    private Epic epicInTeam(UUID epicId, UUID teamId) {
        Epic epic = epics.findById(epicId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Epic not found"));
        if (!epic.getTeam().getId().equals(teamId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Epic belongs to a different team than the ticket");
        }
        return epic;
    }

    private static String requireNonBlank(String value, String field) {
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must not be blank");
        }
        return trimmed;
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
