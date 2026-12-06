package com.itops.manager.repository;

import com.itops.manager.entity.TicketComment;
import org.springframework.data.jpa.repository.JpaRepository;

/** ticket_comments tablosu için Spring Data JPA deposu. */
public interface TicketCommentRepository extends JpaRepository<TicketComment, Long> {
}
