package com.drivefleet.api.model.driverapp;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Bodies of the driver-app API (see docs/driver-api-v1.md). Times sent by the app are epoch milliseconds (UTC).
 */
public final class DriverAppModels {

    private DriverAppModels() {
    }

    public record DeviceInfo(@NotBlank @Size(max = 36) String id, @Size(max = 80) String model,
                             @Size(max = 40) String os, @Size(max = 40) String appVersion) {
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password, @Valid DeviceInfo device) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record DriverRef(Long id, String name) {
    }

    public record TokenResponse(String accessToken, String refreshToken, long expiresIn, DriverRef driver) {
    }

    public record CompanyRef(Long id, String name, int speedLimitKmh, int speedLimitCityKmh, String timezone) {
    }

    public record VehicleRef(Long id, String plate, String fuelType, BigDecimal engineLitres, String adapterAddress) {
    }

    public record ShiftRef(String start, String end, List<Integer> days) {
    }

    public record ConsentRef(String version, boolean accepted) {
    }

    public record Tracking(int batchSeconds, int heartbeatSeconds, int tripEndStillSeconds) {
    }

    public record Config(DriverRef driver, CompanyRef company, VehicleRef vehicle, ShiftRef shift,
                         ConsentRef consent, Tracking tracking) {
    }

    public record ConsentRequest(@NotBlank @Size(max = 40) String version, @NotNull Long acceptedAt) {
    }

    public record PairRequest(@NotBlank String adapterAddress) {
    }
}
