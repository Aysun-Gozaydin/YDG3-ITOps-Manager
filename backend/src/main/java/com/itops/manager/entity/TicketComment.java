package com.itops.manager.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.Immutable;

import java.time.OffsetDateTime;

/** ticket_comments (tablo 15). Yorumlar durum geçmişinden AYRI saklanır; yalnızca eklenir. */
@Entity
@Table(name = "ticket_comments")
@Immutable
public class TicketComment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "comment_id")
    private Long commentId;

    @Column(name = "ticket_id", nullable = false)
    private Integer ticketId;

    @Column(name = "author_id", nullable = false)
    private Integer authorId;

    @Column(name = "body", nullable = false, length = 2000)
    private String body;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected TicketComment() {
    }

    public TicketComment(Integer ticketId, Integer authorId, String body) {
        this.ticketId = ticketId;
        this.authorId = authorId;
        this.body = body;
    }

    public Long getCommentId() { return commentId; }
    public Integer getTicketId() { return ticketId; }
    public Integer getAuthorId() { return authorId; }
    public String getBody() { return body; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
