package com.drivefleet.api.entity.usermanagement;

import com.drivefleet.api.base.BasicAuditing;
import com.drivefleet.api.entity.Company;
import com.drivefleet.api.enums.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Anyone who signs in: managers (dashboard, by e-mail or user name) and drivers (driver app, by the user name
 * the manager gave them; drivers have no e-mail).
 */
@Setter
@Getter
@Entity
@Table(name = "APP_USER")
public class Users extends BasicAuditing<Long> {

    @Column(name = "FULL_NAME", nullable = false, length = 120)
    private String fullName;

    @Column(name = "USER_NAME", unique = true, nullable = false, length = 60)
    private String username;

    @Column(name = "PASSWORD", nullable = false)
    private String password;

    @Column(name = "EMAIL", unique = true, length = 200)
    private String email;

    @Column(name = "CONTACT_NUMBER", length = 30)
    private String contactNumber;

    @Column(name = "SOFT_DELETED", nullable = false)
    private boolean softDeleted = false;

    @Column(name = "DISABLED", nullable = false)
    private boolean disabled = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "USER_STATUS", nullable = false, length = 20)
    private UserStatus userStatus = UserStatus.ACTIVE;

    /** Wrong passwords in a row; reset by a successful sign-in (see LoginAttempts). */
    @Column(name = "FAILED_LOGIN_ATTEMPTS")
    private Integer failedLoginAttempts = 0;

    /** Sign-in is refused until this time (UTC) after too many wrong passwords; null = not locked. */
    @Column(name = "LOCKED_UNTIL")
    private LocalDateTime lockedUntil;

    /** The company (tenant) this user works for; null only for platform administrators. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "COMPANY_ID")
    private Company company;

    @ManyToMany
    @JoinTable(name = "APP_USER_ROLE",
            joinColumns = @JoinColumn(name = "USER_ID"),
            inverseJoinColumns = @JoinColumn(name = "ROLE_ID"))
    private Set<Role> roles = new HashSet<>();
}
