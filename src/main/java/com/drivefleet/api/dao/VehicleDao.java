package com.drivefleet.api.dao;

import com.drivefleet.api.entity.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Every query takes the company id, so a company only ever sees its own vehicles. */
public interface VehicleDao extends JpaRepository<Vehicle, Long> {

    Optional<Vehicle> findByIdAndCompanyId(Long id, Long companyId);

    List<Vehicle> findByCompanyIdOrderByPlate(Long companyId);

    List<Vehicle> findByCompanyIdAndArchivedFalseOrderByPlate(Long companyId);

    Optional<Vehicle> findByCompanyIdAndAdapterAddressAndArchivedFalse(Long companyId, String adapterAddress);

    boolean existsByCompanyIdAndPlateAndIdNot(Long companyId, String plate, Long id);

    boolean existsByCompanyIdAndPlate(Long companyId, String plate);

    boolean existsByCompanyIdAndAdapterAddressAndIdNot(Long companyId, String adapterAddress, Long id);

    boolean existsByCompanyIdAndAdapterAddress(Long companyId, String adapterAddress);
}
