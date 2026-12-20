package com.drivefleet.api.service;

import com.drivefleet.api.dao.WorkScheduleDao;
import com.drivefleet.api.entity.Driver;
import com.drivefleet.api.entity.WorkSchedule;
import com.drivefleet.api.exception.FieldValidationException;
import com.drivefleet.api.exception.NotFoundException;
import com.drivefleet.api.model.WorkScheduleModel;
import com.drivefleet.api.security.TenantService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** Company work hours and per-driver overrides. Tracking only runs inside these hours. */
@Service
@RequiredArgsConstructor
public class WorkScheduleService {

    private final WorkScheduleDao workScheduleDao;
    private final CompanyService companyService;
    private final DriverService driverService;
    private final TenantService tenantService;

    @Transactional(readOnly = true)
    public WorkScheduleModel companyDefault() {
        return workScheduleDao.findByCompanyIdAndDriverIsNull(tenantService.companyId()).map(WorkScheduleService::toModel)
                .orElseThrow(() -> new NotFoundException("No work hours set"));
    }

    @Transactional
    public WorkScheduleModel saveCompanyDefault(WorkScheduleModel model) {
        WorkSchedule row = workScheduleDao.findByCompanyIdAndDriverIsNull(tenantService.companyId())
                .orElseGet(WorkSchedule::new);
        row.setCompany(companyService.current());
        return toModel(workScheduleDao.save(apply(row, model)));
    }

    /** The driver's own hours, or empty when the driver follows the company hours. */
    @Transactional(readOnly = true)
    public Optional<WorkScheduleModel> driverOwn(Long driverId) {
        driverService.find(driverId);
        return workScheduleDao.findByCompanyIdAndDriverId(tenantService.companyId(), driverId).map(WorkScheduleService::toModel);
    }

    @Transactional
    public WorkScheduleModel saveDriver(Long driverId, WorkScheduleModel model) {
        Driver driver = driverService.find(driverId);
        WorkSchedule row = workScheduleDao.findByCompanyIdAndDriverId(tenantService.companyId(), driverId)
                .orElseGet(WorkSchedule::new);
        row.setCompany(driver.getCompany());
        row.setDriver(driver);
        return toModel(workScheduleDao.save(apply(row, model)));
    }

    @Transactional
    public void clearDriver(Long driverId) {
        driverService.find(driverId);
        workScheduleDao.findByCompanyIdAndDriverId(tenantService.companyId(), driverId).ifPresent(workScheduleDao::delete);
    }

    /** The driver's own hours if set, else the company's. */
    @Transactional(readOnly = true)
    public Optional<WorkScheduleModel> effective(Long companyId, Long driverId) {
        return workScheduleDao.findByCompanyIdAndDriverId(companyId, driverId)
                .or(() -> workScheduleDao.findByCompanyIdAndDriverIsNull(companyId))
                .map(WorkScheduleService::toModel);
    }

    private static WorkSchedule apply(WorkSchedule row, WorkScheduleModel model) {
        if (model.days().stream().anyMatch(d -> d < 1 || d > 7)) {
            throw new FieldValidationException("days", "VALIDATION.DAYS", "days must be 1 (Monday) to 7 (Sunday)");
        }
        if (model.start().equals(model.end())) {
            throw new FieldValidationException("end", "VALIDATION.HOURS", "start and end must differ");
        }
        row.setDays(model.days().stream().distinct().map(String::valueOf).collect(Collectors.joining(",")));
        row.setStartTime(LocalTime.parse(model.start()));
        row.setEndTime(LocalTime.parse(model.end()));
        return row;
    }

    static WorkScheduleModel toModel(WorkSchedule row) {
        List<Integer> days = Arrays.stream(row.getDays().split(",")).map(Integer::valueOf).toList();
        return new WorkScheduleModel(days, hhmm(row.getStartTime()), hhmm(row.getEndTime()));
    }

    private static String hhmm(LocalTime t) {
        return String.format("%02d:%02d", t.getHour(), t.getMinute());
    }
}
