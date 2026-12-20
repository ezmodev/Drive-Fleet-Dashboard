package com.drivefleet.api.model;

import com.drivefleet.api.enums.DriverStatus;

public record DriverModel(Long id, String name, String phone, String username, DriverStatus status, VehicleRef vehicle) {

    public record VehicleRef(Long id, String plate) {
    }
}
