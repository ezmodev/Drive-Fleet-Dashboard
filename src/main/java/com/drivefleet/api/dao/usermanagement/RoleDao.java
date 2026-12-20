package com.drivefleet.api.dao.usermanagement;

import com.drivefleet.api.entity.usermanagement.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RoleDao extends JpaRepository<Role, Long> {

    Optional<Role> findByName(String name);
}
