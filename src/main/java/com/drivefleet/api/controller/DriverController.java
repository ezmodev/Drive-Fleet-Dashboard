package com.drivefleet.api.controller;

import com.drivefleet.api.model.DriverModel;
import com.drivefleet.api.model.DriverRequests;
import com.drivefleet.api.model.WorkScheduleModel;
import com.drivefleet.api.service.DriverService;
import com.drivefleet.api.service.WorkScheduleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Dashboard: drivers, their sign-in, which vehicle each one drives, and their own work hours. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/drivers")
@PreAuthorize("hasRole('MANAGER')")
public class DriverController {

    private final DriverService driverService;
    private final WorkScheduleService workScheduleService;

    @GetMapping
    public List<DriverModel> list() {
        return driverService.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DriverModel create(@Valid @RequestBody DriverRequests.Create request) {
        return driverService.create(request);
    }

    @GetMapping("/{id}")
    public DriverModel get(@PathVariable Long id) {
        return driverService.get(id);
    }

    @PutMapping("/{id}")
    public DriverModel update(@PathVariable Long id, @Valid @RequestBody DriverRequests.Update request) {
        return driverService.update(id, request);
    }

    @PostMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@PathVariable Long id, @Valid @RequestBody DriverRequests.Password request) {
        driverService.setPassword(id, request);
    }

    @PostMapping("/{id}/assignment")
    public DriverModel assign(@PathVariable Long id, @RequestBody DriverRequests.Assign request) {
        return driverService.assign(id, request.vehicleId());
    }

    @GetMapping("/{id}/assignments")
    public List<DriverRequests.Assignment> assignments(@PathVariable Long id) {
        return driverService.history(id);
    }

    /** 204 when the driver follows the company hours. */
    @GetMapping("/{id}/work-schedule")
    public ResponseEntity<WorkScheduleModel> workSchedule(@PathVariable Long id) {
        return workScheduleService.driverOwn(id).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }

    @PutMapping("/{id}/work-schedule")
    public WorkScheduleModel saveWorkSchedule(@PathVariable Long id, @Valid @RequestBody WorkScheduleModel model) {
        return workScheduleService.saveDriver(id, model);
    }

    /** Back to the company hours. */
    @DeleteMapping("/{id}/work-schedule")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearWorkSchedule(@PathVariable Long id) {
        workScheduleService.clearDriver(id);
    }
}
