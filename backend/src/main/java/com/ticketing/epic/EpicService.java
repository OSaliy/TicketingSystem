package com.ticketing.epic;

import com.ticketing.team.Team;
import com.ticketing.team.TeamRepository;
import com.ticketing.ticket.TicketRepository;
import com.ticketing.user.User;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EpicService {

    private final EpicRepository epics;
    private final TeamRepository teams;
    private final TicketRepository tickets;

    public EpicService(EpicRepository epics, TeamRepository teams, TicketRepository tickets) {
        this.epics = epics;
        this.teams = teams;
        this.tickets = tickets;
    }

    @Transactional(readOnly = true)
    public List<Epic> listByTeam(UUID teamId) {
        if (!teams.existsById(teamId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found");
        }
        return epics.findByTeamIdOrderByCreatedAtAsc(teamId);
    }

    @Transactional
    public Epic create(UUID teamId, String rawTitle, String description, User createdBy) {
        Team team = teams.findById(teamId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"));
        return epics.save(new Epic(team, rawTitle.trim(), normalizeDescription(description), createdBy));
    }

    /** Title and description only — the epic's team is immutable. */
    @Transactional
    public Epic update(UUID id, String rawTitle, String description) {
        Epic epic = get(id);
        epic.setTitle(rawTitle.trim());
        epic.setDescription(normalizeDescription(description));
        return epic;
    }

    @Transactional
    public void delete(UUID id) {
        Epic epic = get(id);
        if (tickets.existsByEpicId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Epic still has tickets. Move or delete them before deleting the epic.");
        }
        epics.delete(epic);
    }

    private Epic get(UUID id) {
        return epics.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Epic not found"));
    }

    private static String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String trimmed = description.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
