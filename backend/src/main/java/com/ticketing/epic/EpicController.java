package com.ticketing.epic;

import com.ticketing.epic.EpicDtos.CreateEpicRequest;
import com.ticketing.epic.EpicDtos.EpicResponse;
import com.ticketing.epic.EpicDtos.UpdateEpicRequest;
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
@RequestMapping("/api/epics")
public class EpicController {

    private final EpicService epicService;
    private final UserRepository users;

    public EpicController(EpicService epicService, UserRepository users) {
        this.epicService = epicService;
        this.users = users;
    }

    @GetMapping
    public List<EpicResponse> listByTeam(@RequestParam("teamId") UUID teamId) {
        return epicService.listByTeam(teamId).stream().map(EpicResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EpicResponse create(@Valid @RequestBody CreateEpicRequest request, Authentication authentication) {
        User currentUser = users.findByEmailIgnoreCase(authentication.getName()).orElse(null);
        return EpicResponse.from(
                epicService.create(request.teamId(), request.title(), request.description(), currentUser));
    }

    @PatchMapping("/{id}")
    public EpicResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateEpicRequest request) {
        return EpicResponse.from(epicService.update(id, request.title(), request.description()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        epicService.delete(id);
    }
}
