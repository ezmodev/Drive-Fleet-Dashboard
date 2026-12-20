package com.drivefleet.api.model;

import com.drivefleet.api.enums.FuelType;

import java.math.BigDecimal;

public record VehicleModel(Long id, String plate, String make, String model, Integer year, FuelType fuelType,
                           BigDecimal engineLitres, BigDecimal tankLitres, Integer odometerKm, String adapterAddress, boolean archived,
                           Ref currentDriver) {

    public record Ref(Long id, String name) {
    }
}
