package com.drivefleet.api.service.usermanagement;

import com.drivefleet.api.dao.CompanyDao;
import com.drivefleet.api.dao.WorkScheduleDao;
import com.drivefleet.api.dao.usermanagement.RoleDao;
import com.drivefleet.api.dao.usermanagement.UserDao;
import com.drivefleet.api.entity.Company;
import com.drivefleet.api.entity.WorkSchedule;
import com.drivefleet.api.entity.usermanagement.Users;
import com.drivefleet.api.enums.UserStatus;
import com.drivefleet.api.exception.DuplicateValueException;
import com.drivefleet.api.exception.ForbiddenException;
import com.drivefleet.api.exception.NotFoundException;
import com.drivefleet.api.exception.ValidationException;
import com.drivefleet.api.model.usermanagement.ChangePasswordRequest;
import com.drivefleet.api.model.usermanagement.JwtTokenModel;
import com.drivefleet.api.model.usermanagement.LoginRequestModel;
import com.drivefleet.api.model.usermanagement.RegisterCompanyRequest;
import com.drivefleet.api.model.usermanagement.SessionModel;
import com.drivefleet.api.security.AccountAuthorities;
import com.drivefleet.api.security.FleetPrincipal;
import com.drivefleet.api.security.Roles;
import com.drivefleet.api.security.TenantService;
import com.drivefleet.api.util.JwtTokenUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

/** Dashboard sign-in, session refresh, own password, and company sign-up. */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserManagementBusiness {

    /** A driver account tried to sign in to the dashboard. */
    public static final String USE_DRIVER_APP = "USE_DRIVER_APP";
    public static final String SIGNUP_CLOSED = "SIGNUP_CLOSED";

    private final AuthenticationManager authenticationManager;
    private final JwtTokenUtil jwtTokenUtil;
    private final UserDao userDao;
    private final RoleDao roleDao;
    private final CompanyDao companyDao;
    private final WorkScheduleDao workScheduleDao;
    private final PasswordEncoder passwordEncoder;
    private final TenantService tenantService;

    @Value("${fleet.signup-enabled:true}")
    private boolean signupEnabled;

    public JwtTokenModel login(LoginRequestModel request) {
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.username().trim(), request.password()));
        boolean dashboardRole = authentication.getAuthorities().stream()
                .anyMatch(a -> Roles.DASHBOARD.stream().anyMatch(r -> ("ROLE_" + r).equals(a.getAuthority())));
        if (!dashboardRole) {
            throw new ForbiddenException(USE_DRIVER_APP);
        }
        return issueToken(authentication);
    }

    @Transactional(readOnly = true)
    public JwtTokenModel refresh() {
        Users user = currentUser();
        if (user.isDisabled() || !user.getUserStatus().canSignIn()) {
            throw new DisabledException("This account is disabled");
        }
        List<GrantedAuthority> authorities = AccountAuthorities.of(user);
        FleetPrincipal principal = new FleetPrincipal(user.getId(), user.getUsername(),
                user.getCompany() == null ? null : user.getCompany().getId(), null);
        return issueToken(UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities));
    }

    @Transactional(readOnly = true)
    public SessionModel.SessionUser currentSessionUser() {
        return toSessionUser(currentUser().getId());
    }

    @Transactional(readOnly = true)
    public SessionModel.SessionUser toSessionUser(Long userId) {
        Users user = userDao.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
        Company company = user.getCompany();
        return new SessionModel.SessionUser(user.getId(), user.getUsername(), user.getFullName(),
                user.getRoles().stream().map(r -> r.getName()).sorted().toList(),
                company == null ? null : company.getId(), company == null ? null : company.getName(),
                user.getUserStatus() == UserStatus.NEW_REGISTER);
    }

    @Transactional
    public JwtTokenModel changePassword(ChangePasswordRequest request) {
        Users user = currentUser();
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new ValidationException("The current password is incorrect");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPassword())) {
            throw new ValidationException("The new password must be different from the current one");
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        if (user.getUserStatus() == UserStatus.NEW_REGISTER) {
            user.setUserStatus(UserStatus.ACTIVE);
        }
        userDao.save(user);
        return refresh();
    }

    /**
     * A new company signs up and its first manager is created. Default work hours: Saturday to Thursday,
     * 08:00 to 17:00, which the manager can change. Can be switched off with fleet.signup-enabled=false.
     */
    @Transactional
    public JwtTokenModel register(RegisterCompanyRequest request) {
        if (!signupEnabled) {
            throw new ForbiddenException(SIGNUP_CLOSED);
        }
        String username = request.username().trim();
        String email = request.email().trim();
        if (userDao.existsByUsernameIgnoreCase(username)) {
            throw new DuplicateValueException("username", "VALIDATION.DUPLICATE_USERNAME", "This user name is already used");
        }
        if (userDao.existsByEmailIgnoreCase(email)) {
            throw new DuplicateValueException("email", "VALIDATION.DUPLICATE_EMAIL", "This e-mail is already registered");
        }
        Company company = new Company();
        company.setName(request.companyName().trim());
        companyDao.save(company);

        Users user = new Users();
        user.setFullName(request.fullName().trim());
        user.setUsername(username);
        user.setEmail(email);
        user.setContactNumber(request.phone());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setCompany(company);
        user.setRoles(Set.of(roleDao.findByName(Roles.MANAGER).orElseThrow()));
        userDao.save(user);

        WorkSchedule hours = new WorkSchedule();
        hours.setCompany(company);
        hours.setDays("6,7,1,2,3,4");
        hours.setStartTime(LocalTime.of(8, 0));
        hours.setEndTime(LocalTime.of(17, 0));
        workScheduleDao.save(hours);
        log.info("Company {} signed up", company.getId());

        FleetPrincipal principal = new FleetPrincipal(user.getId(), username, company.getId(), null);
        return issueToken(UsernamePasswordAuthenticationToken.authenticated(principal, null, AccountAuthorities.of(user)));
    }

    private Users currentUser() {
        Long id = tenantService.principal().id();
        return userDao.findById(id)
                .filter(user -> !user.isSoftDeleted())
                .orElseThrow(() -> new NotFoundException("User not found with ID: " + id));
    }

    private JwtTokenModel issueToken(Authentication authentication) {
        String token = jwtTokenUtil.generateJWTToken(authentication);
        Instant expiresAt = Instant.now().plusMillis(jwtTokenUtil.expirationMillis());
        return new JwtTokenModel(token, expiresAt, ((FleetPrincipal) authentication.getPrincipal()).id());
    }
}
