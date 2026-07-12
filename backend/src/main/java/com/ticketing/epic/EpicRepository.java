package com.ticketing.epic;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EpicRepository extends JpaRepository<Epic, UUID> {

    List<Epic> findByTeamId(UUID teamId);

    List<Epic> findByTeamIdOrderByCreatedAtAsc(UUID teamId);

    boolean existsByTeamId(UUID teamId);
}
