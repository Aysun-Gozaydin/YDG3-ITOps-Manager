package com.itops.manager.repository;

import com.itops.manager.entity.SupportTicket;
import org.springframework.data.jpa.repository.JpaRepository;

/** support_tickets tablosu için Spring Data JPA deposu (yazma işlemleri; listeler TicketQueryRepository'de). */
public interface SupportTicketRepository extends JpaRepository<SupportTicket, Integer> {
}
