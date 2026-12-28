package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.TechnicianAvailability;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TechnicianAvailabilityRepository extends JpaRepository<TechnicianAvailability, UUID> {
    List<TechnicianAvailability> findByCompanyIdAndTechnicianId(UUID companyId, UUID technicianId);
    void deleteByCompanyIdAndTechnicianId(UUID companyId, UUID technicianId);
}
