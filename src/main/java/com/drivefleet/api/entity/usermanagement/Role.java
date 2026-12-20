package com.drivefleet.api.entity.usermanagement;

import com.drivefleet.api.base.BasicAuditing;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
@Entity
@Table(name = "ROLE")
public class Role extends BasicAuditing<Long> {

    /** Code, e.g. MANAGER (see {@link com.drivefleet.api.security.Roles}). */
    @Column(name = "NAME", unique = true, nullable = false, length = 50)
    private String name;
}
