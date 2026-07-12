package com.ticketing.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public final class TicketDtos {

    private TicketDtos() {
    }

    public record CreateTicketRequest(
            @NotNull UUID teamId,
            @NotNull TicketType type,
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 20000) String body,
            UUID epicId) {
    }

    /**
     * Partial update. Absent fields stay unchanged. For {@code epicId},
     * absent means "no change" while an explicit JSON null clears the epic
     * (Jackson maps absent -> null, null -> Optional.empty()).
     */
    public record UpdateTicketRequest(
            UUID teamId,
            Optional<UUID> epicId,
            @Size(max = 200) String title,
            @Size(max = 20000) String body,
            TicketType type,
            TicketState state) {
    }

    public record TicketResponse(
            UUID id,
            UUID teamId,
            UUID epicId,
            String title,
            String body,
            TicketType type,
            TicketState state,
            UUID assigneeId,
            UUID createdById,
            Instant createdAt,
            Instant updatedAt) {

        static TicketResponse from(Ticket ticket) {
            // only proxy ids are read here, safe outside a transaction
            return new TicketResponse(
                    ticket.getId(),
                    ticket.getTeam().getId(),
                    ticket.getEpic() == null ? null : ticket.getEpic().getId(),
                    ticket.getTitle(),
                    ticket.getDescription(),
                    ticket.getType(),
                    ticket.getState(),
                    ticket.getAssignee() == null ? null : ticket.getAssignee().getId(),
                    ticket.getCreatedBy() == null ? null : ticket.getCreatedBy().getId(),
                    ticket.getCreatedAt(),
                    ticket.getUpdatedAt());
        }
    }
}
