package com.drivefleet.api.service;

import com.drivefleet.api.dao.DriverDao;
import com.drivefleet.api.dao.RefreshTokenDao;
import com.drivefleet.api.dao.VehicleAssignmentDao;
import com.drivefleet.api.dao.usermanagement.RoleDao;
import com.drivefleet.api.dao.usermanagement.UserDao;
import com.drivefleet.api.entity.Driver;
import com.drivefleet.api.entity.Vehicle;
import com.drivefleet.api.entity.VehicleAssignment;
import com.drivefleet.api.entity.usermanagement.Users;
import com.drivefleet.api.enums.DriverStatus;
import com.drivefleet.api.exception.DuplicateValueException;
import com.drivefleet.api.exception.NotFoundException;
import com.drivefleet.api.exception.ResourceExists;
import com.drivefleet.api.model.DriverModel;
import com.drivefleet.api.model.DriverRequests;
import com.drivefleet.api.security.Roles;
import com.drivefleet.api.security.TenantService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The company's drivers, their driver-app sign-in, and which vehicle each one drives. */
@Service
@RequiredArgsConstructor
public class DriverService {

    public static final String VEHICLE_ARCHIVED = "VEHICLE_ARCHIVED";
    public static final String DRIVER_DISABLED = "DRIVER_DISABLED";

    private final DriverDao driverDao;
    private final UserDao userDao;
    private final RoleDao roleDao;
    private final VehicleAssignmentDao assignmentDao;
    private final RefreshTokenDao refreshTokenDao;
    private final VehicleService vehicleService;
    private final CompanyService companyService;
    private final TenantService tenantService;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public List<DriverModel> list() {
        Long companyId = tenantService.companyId();
        Map<Long, VehicleAssignment> current = assignmentDao.findByCompanyIdAndToAtIsNull(companyId).stream()
                .collect(Collectors.toMap(a -> a.getDriver().getId(), Function.identity()));
        return driverDao.findByCompanyIdOrderByName(companyId).stream()
                .map(d -> toModel(d, current.get(d.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public DriverModel get(Long id) {
        return toModel(find(id));
    }

    @Transactional
    public DriverModel create(DriverRequests.Create request) {
        String username = request.username().trim();
        if (userDao.existsByUsernameIgnoreCase(username)) {
            throw new DuplicateValueException("username", "VALIDATION.DUPLICATE_USERNAME", "This user name is already used");
        }
        Users user = new Users();
        user.setFullName(request.name().trim());
        user.setUsername(username);
        user.setContactNumber(request.phone());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setCompany(companyService.current());
        user.setRoles(Set.of(roleDao.findByName(Roles.DRIVER).orElseThrow()));
        userDao.save(user);

        Driver driver = new Driver();
        driver.setCompany(user.getCompany());
        driver.setUser(user);
        driver.setName(request.name().trim());
        driver.setPhone(request.phone());
        driverDao.save(driver);
        if (request.vehicleId() != null) {
            assign(driver.getId(), request.vehicleId());
        }
        return get(driver.getId());
    }

    @Transactional
    public DriverModel update(Long id, DriverRequests.Update request) {
        Driver driver = find(id);
        driver.setName(request.name().trim());
        driver.setPhone(request.phone());
        driver.setStatus(request.status());
        Users user = driver.getUser();
        user.setFullName(request.name().trim());
        user.setContactNumber(request.phone());
        user.setDisabled(request.status() == DriverStatus.DISABLED);
        driverDao.save(driver);
        userDao.save(user);
        if (request.status() == DriverStatus.DISABLED) {
            // off the vehicle and signed out of every phone
            assignmentDao.closeOpen(tenantService.companyId(), id, -1L, Instant.now());
            refreshTokenDao.revokeAll(user.getId(), Instant.now());
        }
        return get(id);
    }

    /** The manager sets a new password; the driver is signed out of every phone. */
    @Transactional
    public void setPassword(Long id, DriverRequests.Password request) {
        Users user = find(id).getUser();
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userDao.save(user);
        refreshTokenDao.revokeAll(user.getId(), Instant.now());
    }

    /**
     * Puts the driver on a vehicle from now on (or takes them off any, with null). The driver's previous vehicle and
     * the vehicle's previous driver are released; the history keeps who drove what and when.
     */
    @Transactional
    public DriverModel assign(Long driverId, Long vehicleId) {
        Driver driver = find(driverId);
        Vehicle vehicle = null;
        if (vehicleId != null) {
            vehicle = vehicleService.find(vehicleId);
            if (vehicle.isArchived()) {
                throw new ResourceExists(VEHICLE_ARCHIVED);
            }
            if (driver.getStatus() != DriverStatus.ACTIVE) {
                throw new ResourceExists(DRIVER_DISABLED);
            }
            var current = assignmentDao.findByDriverIdAndToAtIsNull(driverId);
            if (current.isPresent() && current.get().getVehicle().getId().equals(vehicleId)) {
                return toModel(driver);
            }
        }
        Instant now = Instant.now();
        assignmentDao.closeOpen(tenantService.companyId(), driverId, vehicleId == null ? -1L : vehicleId, now);
        if (vehicle != null) {
            VehicleAssignment assignment = new VehicleAssignment();
            assignment.setCompany(driver.getCompany());
            assignment.setDriver(driver);
            assignment.setVehicle(vehicle);
            assignment.setFromAt(now);
            assignmentDao.save(assignment);
        }
        return toModel(find(driverId));
    }

    @Transactional(readOnly = true)
    public List<DriverRequests.Assignment> history(Long driverId) {
        find(driverId);
        return assignmentDao.findByCompanyIdAndDriverIdOrderByFromAtDesc(tenantService.companyId(), driverId).stream()
                .map(a -> new DriverRequests.Assignment(a.getId(),
                        new DriverModel.VehicleRef(a.getVehicle().getId(), a.getVehicle().getPlate()),
                        a.getFromAt(), a.getToAt()))
                .toList();
    }

    public Driver find(Long id) {
        return driverDao.findByIdAndCompanyId(id, tenantService.companyId())
                .orElseThrow(() -> new NotFoundException("Driver not found with ID: " + id));
    }

    private DriverModel toModel(Driver d) {
        return toModel(d, assignmentDao.findByDriverIdAndToAtIsNull(d.getId()).orElse(null));
    }

    static DriverModel toModel(Driver d, VehicleAssignment current) {
        DriverModel.VehicleRef vehicle = current == null ? null
                : new DriverModel.VehicleRef(current.getVehicle().getId(), current.getVehicle().getPlate());
        return new DriverModel(d.getId(), d.getName(), d.getPhone(), d.getUser().getUsername(), d.getStatus(), vehicle);
    }
}
