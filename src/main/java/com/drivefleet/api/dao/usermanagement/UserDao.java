package com.drivefleet.api.dao.usermanagement;

import com.drivefleet.api.entity.usermanagement.Users;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserDao extends JpaRepository<Users, Long> {

    Optional<Users> findFirstByEmailIgnoreCaseOrUsernameIgnoreCase(String email, String username);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);
}
