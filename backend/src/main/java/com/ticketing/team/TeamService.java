package com.ticketing.team;

import com.ticketing.epic.EpicRepository;
import com.ticketing.ticket.TicketRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TeamService {

    private final TeamRepository teams;
    private final EpicRepository epics;
    private final TicketRepository tickets;

    public TeamService(TeamRepository teams, EpicRepository epics, TicketRepository tickets) {
        this.teams = teams;
        this.epics = epics;
        this.tickets = tickets;
    }

    @Transactional(readOnly = true)
    public List<Team> list() {
        return teams.findAll(Sort.by(Sort.Order.asc("name").ignoreCase()));
    }

    @Transactional
    public Team create(String rawName, String description) {
        String name = rawName.trim();
        if (teams.existsByNameIgnoreCase(name)) {
            throw duplicateName(name);
        }
        try {
            return teams.saveAndFlush(new Team(name, normalizeDescription(description)));
        } catch (DataIntegrityViolationException e) {
            // Lost the race against a concurrent create with the same name
            throw duplicateName(name);
        }
    }

    @Transactional
    public Team rename(UUID id, String rawName) {
        Team team = get(id);
        String name = rawName.trim();
        teams.findByNameIgnoreCase(name)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw duplicateName(name);
                });
        team.setName(name);
        try {
            return teams.saveAndFlush(team);
        } catch (DataIntegrityViolationException e) {
            throw duplicateName(name);
        }
    }

    @Transactional
    public void delete(UUID id) {
        Team team = get(id);
        if (epics.existsByTeamId(id) || tickets.existsByTeamId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Team still has epics or tickets. Move or delete them before deleting the team.");
        }
        teams.delete(team);
    }

    private Team get(UUID id) {
        return teams.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"));
    }

    private static ResponseStatusException duplicateName(String name) {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "A team named \"" + name + "\" already exists");
    }

    private static String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String trimmed = description.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
