package com.ticketing.comment;

import com.ticketing.comment.CommentDtos.CommentResponse;
import com.ticketing.ticket.Ticket;
import com.ticketing.ticket.TicketRepository;
import com.ticketing.user.User;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CommentService {

    private final CommentRepository comments;
    private final TicketRepository tickets;

    public CommentService(CommentRepository comments, TicketRepository tickets) {
        this.comments = comments;
        this.tickets = tickets;
    }

    /** Chronological, oldest first. Maps to DTOs inside the transaction (lazy author). */
    @Transactional(readOnly = true)
    public List<CommentResponse> list(UUID ticketId) {
        requireTicket(ticketId);
        return comments.findByTicketIdOrderByCreatedAtAsc(ticketId).stream()
                .map(CommentResponse::from)
                .toList();
    }

    /**
     * Only inserts a comment row — never touches the ticket entity, so the
     * ticket's modified_at stays put and the ticket does not bubble up on
     * the board.
     */
    @Transactional
    public CommentResponse create(UUID ticketId, String body, User author) {
        Ticket ticket = requireTicket(ticketId);
        // flush so @CreationTimestamp is populated before mapping
        Comment comment = comments.saveAndFlush(new Comment(ticket, author, body.trim()));
        return CommentResponse.from(comment);
    }

    private Ticket requireTicket(UUID ticketId) {
        return tickets.findById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));
    }
}
