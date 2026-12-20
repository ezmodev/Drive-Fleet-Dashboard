package com.drivefleet.api.entity;

import com.drivefleet.api.base.BasicAuditing;
import com.drivefleet.api.enums.FuelType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Setter
@Getter
@Entity
@Table(name = "VEHICLE")
public class Vehicle extends BasicAuditing<Long> {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "COMPANY_ID", nullable = false)
    private Company company;

    /** Unique inside the company. */
    @Column(name = "PLATE", nullable = false, length = 30)
    private String plate;

    @Column(name = "MAKE", length = 60)
    private String make;

    @Column(name = "MODEL", length = 60)
    private String model;

    @Column(name = "MODEL_YEAR")
    private Integer year;

    @Enumerated(EnumType.STRING)
    @Column(name = "FUEL_TYPE", nullable = false, length = 10)
    private FuelType fuelType;

    @Column(name = "ENGINE_LITRES", precision = 4, scale = 2)
    private BigDecimal engineLitres;

    /** Fuel tank size; turns the OBD fuel level (%) into litres for the fuel gap check. */
    @Column(name = "TANK_LITRES", precision = 6, scale = 1)
    private BigDecimal tankLitres;

    @Column(name = "ODOMETER_KM")
    private Integer odometerKm;

    /** Bluetooth address of the OBD adapter fitted in this vehicle (identifies the vehicle when a driver pairs). */
    @Column(name = "ADAPTER_ADDRESS", length = 17)
    private String adapterAddress;

    /** Out of service: hidden from the map and lists, history kept. */
    @Column(name = "ARCHIVED", nullable = false)
    private boolean archived = false;
}
