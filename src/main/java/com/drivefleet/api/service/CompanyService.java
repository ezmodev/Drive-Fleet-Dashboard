package com.drivefleet.api.service;

import com.drivefleet.api.dao.CompanyDao;
import com.drivefleet.api.entity.Company;
import com.drivefleet.api.exception.FieldValidationException;
import com.drivefleet.api.exception.NotFoundException;
import com.drivefleet.api.model.CompanyModel;
import com.drivefleet.api.security.TenantService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.ZoneId;

@Service
@RequiredArgsConstructor
public class CompanyService {

    private final CompanyDao companyDao;
    private final TenantService tenantService;

    @Transactional(readOnly = true)
    public CompanyModel mine() {
        return toModel(current());
    }

    @Transactional
    public CompanyModel update(CompanyModel model) {
        try {
            ZoneId.of(model.timezone());
        } catch (DateTimeException ex) {
            throw new FieldValidationException("timezone", "VALIDATION.TIMEZONE", "Unknown time zone");
        }
        Company company = current();
        company.setName(model.name().trim());
        company.setTimezone(model.timezone());
        company.setSpeedLimitCityKmh(model.speedLimitCityKmh());
        company.setSpeedLimitHighwayKmh(model.speedLimitHighwayKmh());
        company.setFuelGapPct(model.fuelGapPct());
        return toModel(companyDao.save(company));
    }

    public Company current() {
        Long id = tenantService.companyId();
        return companyDao.findById(id).filter(c -> !c.isSoftDeleted())
                .orElseThrow(() -> new NotFoundException("Company not found"));
    }

    static CompanyModel toModel(Company c) {
        return new CompanyModel(c.getId(), c.getName(), c.getTimezone(), c.getSpeedLimitCityKmh(),
                c.getSpeedLimitHighwayKmh(), c.getFuelGapPct(), c.getConsentVersion());
    }
}
