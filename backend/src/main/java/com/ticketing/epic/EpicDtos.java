package com.ticketing.epic;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class EpicDtos {

    private EpicDtos() {
    }

    public record CreateEpicRequest(
            @NotNull UUID teamId,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 5000) String description) {
    }

    /** Team is intentionally absent: an epic's team is immutable. */
    public record UpdateEpicRequest(
            @NotBlank @Size(max = 200) String title,
            @Size(max = 5000) String description) {
    }

    public record EpicResponse(
            UUID id,
            UUID teamId,
            String title,
            String description,
            UUID createdById,
            Instant createdAt,
            Instant updatedAt) {

        static EpicResponse from(Epic epic) {
            // only proxy ids are read here, safe outside a transaction
            return new EpicResponse(
                    epic.getId(),
                    epic.getTeam().getId(),
                    epic.getTitle(),
                    epic.getDescription(),
                    epic.getCreatedBy() == null ? null : epic.getCreatedBy().getId(),
                    epic.getCreatedAt(),
                    epic.getUpdatedAt());
        }
    }
}
