package com.drivefleet.api.dao;

import com.drivefleet.api.entity.WorkSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface WorkScheduleDao extends JpaRepository<WorkSchedule, Long> {

    Optional<WorkSchedule> findByCompanyIdAndDriverIsNull(Long companyId);

    Optional<WorkSchedule> findByCompanyIdAndDriverId(Long companyId, Long driverId);
}
