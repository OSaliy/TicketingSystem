package com.ticketing.ticket;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    List<Ticket> findByTeamId(UUID teamId);

    boolean existsByTeamId(UUID teamId);

    boolean existsByEpicId(UUID epicId);

    List<Ticket> findByEpicId(UUID epicId);

    List<Ticket> findByAssigneeId(UUID assigneeId);

    List<Ticket> findByTeamIdAndState(UUID teamId, TicketState state);
}
