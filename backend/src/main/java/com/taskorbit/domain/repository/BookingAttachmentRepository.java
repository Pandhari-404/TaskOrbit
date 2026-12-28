package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.BookingAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingAttachmentRepository extends JpaRepository<BookingAttachment, UUID> {
    List<BookingAttachment> findByCompanyIdAndBookingId(UUID companyId, UUID bookingId);
}
