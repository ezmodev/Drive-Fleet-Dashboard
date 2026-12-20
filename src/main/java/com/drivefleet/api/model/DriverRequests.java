package com.drivefleet.api.model;

import com.drivefleet.api.enums.DriverStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class DriverRequests {

    private DriverRequests() {
    }

    /** The manager creates the driver's sign-in: a user name and a starting password to give the driver. */
    public record Create(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 30) String phone,
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{3,60}$", message = "VALIDATION.USERNAME") String username,
            @NotBlank @Size(min = 8, max = 100) String password,
            Long vehicleId) {
    }

    public record Update(@NotBlank @Size(max = 120) String name, @Size(max = 30) String phone,
                         @NotNull DriverStatus status) {
    }

    public record Password(@NotBlank @Size(min = 8, max = 100) String password) {
    }

    /** vehicleId null takes the driver off any vehicle. */
    public record Assign(Long vehicleId) {
    }

    public record Assignment(Long id, DriverModel.VehicleRef vehicle, Instant fromAt, Instant toAt) {
    }
}
