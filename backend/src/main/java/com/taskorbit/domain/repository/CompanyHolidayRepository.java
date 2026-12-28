package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.CompanyHoliday;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CompanyHolidayRepository extends JpaRepository<CompanyHoliday, UUID> {
    List<CompanyHoliday> findByCompanyIdOrderByHolidayDateAsc(UUID companyId);
    Optional<CompanyHoliday> findByIdAndCompanyId(UUID id, UUID companyId);
    boolean existsByCompanyIdAndHolidayDate(UUID companyId, LocalDate holidayDate);
}
