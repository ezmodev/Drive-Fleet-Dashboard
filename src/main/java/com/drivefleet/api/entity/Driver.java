package com.drivefleet.api.entity;

import com.drivefleet.api.base.BasicAuditing;
import com.drivefleet.api.entity.usermanagement.Users;
import com.drivefleet.api.enums.DriverStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A driver of the company. Signs in to the driver app with the user name and password the manager set. */
@Setter
@Getter
@Entity
@Table(name = "DRIVER")
public class Driver extends BasicAuditing<Long> {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "COMPANY_ID", nullable = false)
    private Company company;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "USER_ID", nullable = false, unique = true)
    private Users user;

    @Column(name = "NAME", nullable = false, length = 120)
    private String name;

    @Column(name = "PHONE", length = 30)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS", nullable = false, length = 20)
    private DriverStatus status = DriverStatus.ACTIVE;
}
