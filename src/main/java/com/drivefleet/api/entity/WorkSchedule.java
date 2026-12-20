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

import java.time.LocalTime;

/**
 * Work hours in company time. No driver = the company default; a driver's own row replaces it for that driver.
 * Tracking only runs inside these hours. An end before the start means the shift runs past midnight.
 */
@Setter
@Getter
@Entity
@Table(name = "WORK_SCHEDULE")
public class WorkSchedule extends BasicAuditing<Long> {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "COMPANY_ID", nullable = false)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "DRIVER_ID")
    private Driver driver;

    /** ISO days, comma separated: 1 = Monday .. 7 = Sunday. */
    @Column(name = "DAYS", nullable = false, length = 20)
    private String days;

    @Column(name = "START_TIME", nullable = false)
    private LocalTime startTime;

    @Column(name = "END_TIME", nullable = false)
    private LocalTime endTime;
}
