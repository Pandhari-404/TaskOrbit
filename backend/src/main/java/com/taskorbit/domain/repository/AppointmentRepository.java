package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {
    Optional<Appointment> findByIdAndCompanyId(UUID id, UUID companyId);
    List<Appointment> findByCompanyIdAndStartTimeBetweenOrderByStartTimeAsc(UUID companyId, Instant start, Instant end);
    List<Appointment> findTop10ByCompanyIdAndStartTimeAfterOrderByStartTimeAsc(UUID companyId, Instant after);
    List<Appointment> findByCompanyIdAndJobId(UUID companyId, UUID jobId);
    List<Appointment> findByCompanyIdAndTechnicianIdAndStartTimeLessThanAndEndTimeGreaterThan(
            UUID companyId, UUID techId, Instant end, Instant start);
}
