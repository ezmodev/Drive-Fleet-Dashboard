package com.drivefleet.api.dao;

import com.drivefleet.api.entity.Consent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsentDao extends JpaRepository<Consent, Long> {

    boolean existsByDriverIdAndVersion(Long driverId, String version);
}
