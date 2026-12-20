package com.drivefleet.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** A phone running the driver app. The id is the install id the app makes. */
@Setter
@Getter
@Entity
@Table(name = "DEVICE")
public class Device {

    @Id
    @Column(name = "ID", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "COMPANY_ID", nullable = false)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "DRIVER_ID", nullable = false)
    private Driver driver;

    @Column(name = "MODEL", length = 80)
    private String model;

    @Column(name = "OS", length = 40)
    private String os;

    @Column(name = "APP_VERSION", length = 40)
    private String appVersion;

    @Column(name = "LAST_SEEN_AT", nullable = false)
    private Instant lastSeenAt;
}
