package com.drivefleet.api.dao;

import com.drivefleet.api.entity.Driver;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DriverDao extends JpaRepository<Driver, Long> {

    @EntityGraph(attributePaths = "user")
    Optional<Driver> findByIdAndCompanyId(Long id, Long companyId);

    @EntityGraph(attributePaths = "user")
    List<Driver> findByCompanyIdOrderByName(Long companyId);

    Optional<Driver> findByUserId(Long userId);
}
