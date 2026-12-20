package com.drivefleet.api.service;

import com.drivefleet.api.dao.CompanyDao;
import com.drivefleet.api.dao.ConsentDao;
import com.drivefleet.api.dao.DriverDao;
import com.drivefleet.api.dao.VehicleAssignmentDao;
import com.drivefleet.api.entity.Company;
import com.drivefleet.api.entity.Consent;
import com.drivefleet.api.entity.Driver;
import com.drivefleet.api.entity.Vehicle;
import com.drivefleet.api.enums.DriverStatus;
import com.drivefleet.api.exception.ForbiddenException;
import com.drivefleet.api.exception.NotFoundException;
import com.drivefleet.api.exception.ValidationException;
import com.drivefleet.api.model.driverapp.DriverAppModels.*;
import com.drivefleet.api.security.TenantService;
import com.drivefleet.api.service.usermanagement.DriverAuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Driver-app calls that are not tracking data: config, consent and adapter pairing. */
@Service
@RequiredArgsConstructor
public class DriverAppService {

    static final int BATCH_SECONDS = 5;
    static final int HEARTBEAT_SECONDS = 60;
    static final int TRIP_END_STILL_SECONDS = 120;

    private final DriverDao driverDao;
    private final CompanyDao companyDao;
    private final ConsentDao consentDao;
    private final VehicleAssignmentDao assignmentDao;
    private final VehicleService vehicleService;
    private final DriverService driverService;
    private final WorkScheduleService workScheduleService;
    private final TenantService tenantService;

    @Transactional(readOnly = true)
    public Config config() {
        Driver driver = currentDriver();
        Company company = companyDao.findById(driver.getCompany().getId()).orElseThrow();
        VehicleRef vehicle = assignmentDao.findByDriverIdAndToAtIsNull(driver.getId())
                .map(a -> toRef(a.getVehicle())).orElse(null);
        ShiftRef shift = workScheduleService.effective(company.getId(), driver.getId())
                .map(s -> new ShiftRef(s.start(), s.end(), s.days())).orElse(null);
        boolean accepted = consentDao.existsByDriverIdAndVersion(driver.getId(), company.getConsentVersion());
        return new Config(
                new DriverRef(driver.getId(), driver.getName()),
                new CompanyRef(company.getId(), company.getName(), company.getSpeedLimitHighwayKmh(),
                        company.getSpeedLimitCityKmh(), company.getTimezone()),
                vehicle, shift,
                new ConsentRef(company.getConsentVersion(), accepted),
                new Tracking(BATCH_SECONDS, HEARTBEAT_SECONDS, TRIP_END_STILL_SECONDS));
    }

    /** The driver accepted the tracking notice. Sending it again changes nothing. */
    @Transactional
    public void consent(ConsentRequest request) {
        Driver driver = currentDriver();
        Instant acceptedAt = Instant.ofEpochMilli(request.acceptedAt());
        if (acceptedAt.isAfter(Instant.now().plusSeconds(300))) {
            throw new ValidationException("acceptedAt is in the future");
        }
        if (consentDao.existsByDriverIdAndVersion(driver.getId(), request.version())) {
            return;
        }
        Consent consent = new Consent();
        consent.setCompany(driver.getCompany());
        consent.setDriver(driver);
        consent.setVersion(request.version());
        consent.setAcceptedAt(acceptedAt);
        consentDao.save(consent);
    }

    /**
     * The phone found an OBD adapter: its Bluetooth address tells which vehicle this is, and the driver is on that
     * vehicle from now on (the vehicle's previous driver is released).
     */
    @Transactional
    public VehicleRef pair(PairRequest request) {
        Driver driver = currentDriver();
        Vehicle vehicle = vehicleService.findByAdapter(request.adapterAddress());
        driverService.assign(driver.getId(), vehicle.getId());
        return toRef(vehicle);
    }

    /** The calling driver; a disabled driver gets 403 DRIVER_DISABLED so the app stops tracking and signs out. */
    public Driver currentDriver() {
        Driver driver = driverDao.findByIdAndCompanyId(tenantService.driverId(), tenantService.companyId())
                .orElseThrow(() -> new NotFoundException("Driver not found"));
        if (driver.getStatus() != DriverStatus.ACTIVE || driver.getUser().isDisabled()) {
            throw new ForbiddenException(DriverAuthService.DRIVER_DISABLED);
        }
        return driver;
    }

    private static VehicleRef toRef(Vehicle v) {
        return new VehicleRef(v.getId(), v.getPlate(), v.getFuelType().name(), v.getEngineLitres(), v.getAdapterAddress());
    }
}
