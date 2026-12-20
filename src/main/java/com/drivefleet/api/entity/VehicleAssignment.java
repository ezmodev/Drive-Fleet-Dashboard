package com.drivefleet.api.entity;

import com.drivefleet.api.base.BasicAuditing;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** Who drove which vehicle, from when to when. An open row (no end) is the current assignment. */
@Setter
@Getter
@Entity
@Table(name = "VEHICLE_ASSIGNMENT")
public class VehicleAssignment extends BasicAuditing<Long> {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "COMPANY_ID", nullable = false)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "VEHICLE_ID", nullable = false)
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "DRIVER_ID", nullable = false)
    private Driver driver;

    @Column(name = "FROM_AT", nullable = false)
    private Instant fromAt;

    @Column(name = "TO_AT")
    private Instant toAt;
}
