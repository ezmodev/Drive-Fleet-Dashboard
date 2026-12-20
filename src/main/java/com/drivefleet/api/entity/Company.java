package com.drivefleet.api.entity;

import com.drivefleet.api.base.BasicAuditing;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A customer company (tenant) and its fleet settings. */
@Setter
@Getter
@Entity
@Table(name = "COMPANY")
public class Company extends BasicAuditing<Long> {

    @Column(name = "NAME", nullable = false, length = 120)
    private String name;

    @Column(name = "TIMEZONE", nullable = false, length = 60)
    private String timezone = "Africa/Cairo";

    @Column(name = "SPEED_LIMIT_CITY_KMH", nullable = false)
    private int speedLimitCityKmh = 80;

    @Column(name = "SPEED_LIMIT_HIGHWAY_KMH", nullable = false)
    private int speedLimitHighwayKmh = 100;

    /** Fuel receipts more than this % above the measured use raise a FUEL_GAP alert. */
    @Column(name = "FUEL_GAP_PCT", nullable = false)
    private int fuelGapPct = 15;

    /** Version of the tracking notice drivers must accept. */
    @Column(name = "CONSENT_VERSION", nullable = false, length = 40)
    private String consentVersion = "2026-12-19";

    @Column(name = "SOFT_DELETED", nullable = false)
    private boolean softDeleted = false;
}
