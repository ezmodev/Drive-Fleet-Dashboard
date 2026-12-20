package com.drivefleet.api.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The company's fleet settings. id and consentVersion are read-only. */
public record CompanyModel(
        Long id,
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 60) String timezone,
        @Min(20) @Max(200) int speedLimitCityKmh,
        @Min(20) @Max(200) int speedLimitHighwayKmh,
        @Min(1) @Max(100) int fuelGapPct,
        String consentVersion) {
}
