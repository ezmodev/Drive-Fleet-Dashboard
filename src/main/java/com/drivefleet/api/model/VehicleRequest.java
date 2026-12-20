package com.drivefleet.api.model;

import com.drivefleet.api.enums.FuelType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record VehicleRequest(
        @NotBlank @Size(max = 30) String plate,
        @Size(max = 60) String make,
        @Size(max = 60) String model,
        @Min(1980) @Max(2100) Integer year,
        @NotNull FuelType fuelType,
        @DecimalMin("0.5") @DecimalMax("20.0") BigDecimal engineLitres,
        @DecimalMin("10.0") @DecimalMax("2000.0") BigDecimal tankLitres,
        @Min(0) @Max(5_000_000) Integer odometerKm,
        /* Bluetooth address of the OBD adapter, e.g. 00:1D:A5:68:98:8B */
        String adapterAddress) {
}
