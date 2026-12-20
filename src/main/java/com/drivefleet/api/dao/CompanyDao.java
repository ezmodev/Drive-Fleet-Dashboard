package com.drivefleet.api.dao;

import com.drivefleet.api.entity.Company;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyDao extends JpaRepository<Company, Long> {
}
