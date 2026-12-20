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

/** A driver accepted a version of the tracking notice. Kept as legal evidence. */
@Setter
@Getter
@Entity
@Table(name = "CONSENT")
public class Consent extends BasicAuditing<Long> {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "COMPANY_ID", nullable = false)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "DRIVER_ID", nullable = false)
    private Driver driver;

    @Column(name = "VERSION", nullable = false, length = 40)
    private String version;

    @Column(name = "ACCEPTED_AT", nullable = false)
    private Instant acceptedAt;
}
