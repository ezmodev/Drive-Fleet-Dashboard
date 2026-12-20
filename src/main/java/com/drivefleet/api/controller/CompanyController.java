package com.drivefleet.api.controller;

import com.drivefleet.api.model.CompanyModel;
import com.drivefleet.api.model.WorkScheduleModel;
import com.drivefleet.api.service.CompanyService;
import com.drivefleet.api.service.WorkScheduleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in manager's company: fleet settings and default work hours. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/company")
@PreAuthorize("hasRole('MANAGER')")
public class CompanyController {

    private final CompanyService companyService;
    private final WorkScheduleService workScheduleService;

    @GetMapping
    public CompanyModel get() {
        return companyService.mine();
    }

    @PutMapping
    public CompanyModel update(@Valid @RequestBody CompanyModel model) {
        return companyService.update(model);
    }

    @GetMapping("/work-schedule")
    public WorkScheduleModel workSchedule() {
        return workScheduleService.companyDefault();
    }

    @PutMapping("/work-schedule")
    public WorkScheduleModel saveWorkSchedule(@Valid @RequestBody WorkScheduleModel model) {
        return workScheduleService.saveCompanyDefault(model);
    }
}
