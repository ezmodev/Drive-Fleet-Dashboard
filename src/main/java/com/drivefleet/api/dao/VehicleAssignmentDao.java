package com.drivefleet.api.dao;

import com.drivefleet.api.entity.VehicleAssignment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface VehicleAssignmentDao extends JpaRepository<VehicleAssignment, Long> {

    @EntityGraph(attributePaths = "vehicle")
    Optional<VehicleAssignment> findByDriverIdAndToAtIsNull(Long driverId);

    @EntityGraph(attributePaths = "driver")
    Optional<VehicleAssignment> findByVehicleIdAndToAtIsNull(Long vehicleId);

    /** Current assignments of the company, to show each vehicle's driver and each driver's vehicle in lists. */
    @EntityGraph(attributePaths = {"vehicle", "driver"})
    List<VehicleAssignment> findByCompanyIdAndToAtIsNull(Long companyId);

    @EntityGraph(attributePaths = "vehicle")
    List<VehicleAssignment> findByCompanyIdAndDriverIdOrderByFromAtDesc(Long companyId, Long driverId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update VehicleAssignment a set a.toAt = :now where a.company.id = :companyId and a.toAt is null "
            + "and (a.driver.id = :driverId or a.vehicle.id = :vehicleId)")
    int closeOpen(@Param("companyId") Long companyId, @Param("driverId") Long driverId,
                  @Param("vehicleId") Long vehicleId, @Param("now") Instant now);
}
