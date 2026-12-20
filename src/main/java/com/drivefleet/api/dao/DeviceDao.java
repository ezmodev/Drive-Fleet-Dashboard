package com.drivefleet.api.dao;

import com.drivefleet.api.entity.Device;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DeviceDao extends JpaRepository<Device, UUID> {
}
