package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.SupportReply;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SupportReplyRepository extends JpaRepository<SupportReply, UUID> {
    List<SupportReply> findByTicketIdOrderByCreatedAtAsc(UUID ticketId);
}
