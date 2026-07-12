package com.ticketing.team;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class TeamDtos {

    private TeamDtos() {
    }

    public record CreateTeamRequest(
            @NotBlank @Size(max = 100) String name,
            @Size(max = 2000) String description) {
    }

    public record RenameTeamRequest(
            @NotBlank @Size(max = 100) String name) {
    }

    public record TeamResponse(
            UUID id,
            String name,
            String description,
            Instant createdAt,
            Instant updatedAt) {

        static TeamResponse from(Team team) {
            return new TeamResponse(
                    team.getId(),
                    team.getName(),
                    team.getDescription(),
                    team.getCreatedAt(),
                    team.getUpdatedAt());
        }
    }
}
