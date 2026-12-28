package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.TechnicianSkill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TechnicianSkillRepository extends JpaRepository<TechnicianSkill, UUID> {
    List<TechnicianSkill> findByCompanyIdAndTechnicianId(UUID companyId, UUID technicianId);
    List<TechnicianSkill> findByCompanyId(UUID companyId);
    void deleteByCompanyIdAndTechnicianId(UUID companyId, UUID technicianId);
}
