package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.SupportTicket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupportTicketRepository extends JpaRepository<SupportTicket, UUID> {
    List<SupportTicket> findByCompanyIdOrderByCreatedAtDesc(UUID companyId);
    List<SupportTicket> findAllByOrderByCreatedAtDesc();
    Optional<SupportTicket> findByIdAndCompanyId(UUID id, UUID companyId);
    long countByStatusIn(List<String> statuses);
}
