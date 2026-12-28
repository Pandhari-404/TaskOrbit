package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.TechnicianLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TechnicianLocationRepository extends JpaRepository<TechnicianLocation, UUID> {
    List<TechnicianLocation> findTop20ByCompanyIdAndTechnicianIdOrderByRecordedAtDesc(UUID companyId, UUID technicianId);
}
