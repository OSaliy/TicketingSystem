package com.ticketing.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class CommentDtos {

    private CommentDtos() {
    }

    public record CreateCommentRequest(
            @NotBlank @Size(max = 10000) String body) {
    }

    public record CommentResponse(
            UUID id,
            UUID ticketId,
            UUID authorId,
            String authorName,
            String body,
            Instant createdAt) {

        /** Must be called inside a transaction: reads the lazy author. */
        static CommentResponse from(Comment comment) {
            return new CommentResponse(
                    comment.getId(),
                    comment.getTicket().getId(),
                    comment.getAuthor() == null ? null : comment.getAuthor().getId(),
                    comment.getAuthor() == null ? null : comment.getAuthor().getDisplayName(),
                    comment.getBody(),
                    comment.getCreatedAt());
        }
    }
}
