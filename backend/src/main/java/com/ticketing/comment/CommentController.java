package com.ticketing.comment;

import com.ticketing.comment.CommentDtos.CommentResponse;
import com.ticketing.comment.CommentDtos.CreateCommentRequest;
import com.ticketing.user.User;
import com.ticketing.user.UserRepository;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets/{ticketId}/comments")
public class CommentController {

    private final CommentService commentService;
    private final UserRepository users;

    public CommentController(CommentService commentService, UserRepository users) {
        this.commentService = commentService;
        this.users = users;
    }

    @GetMapping
    public List<CommentResponse> list(@PathVariable UUID ticketId) {
        return commentService.list(ticketId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse create(@PathVariable UUID ticketId,
                                  @Valid @RequestBody CreateCommentRequest request,
                                  Authentication authentication) {
        User author = users.findByEmailIgnoreCase(authentication.getName()).orElse(null);
        return commentService.create(ticketId, request.body(), author);
    }
}
