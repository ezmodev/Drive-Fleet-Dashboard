package com.drivefleet.api.model;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/**
 * Work hours in company time: ISO days (1 = Monday .. 7 = Sunday) and HH:mm times.
 * An end before the start means the shift runs past midnight.
 */
public record WorkScheduleModel(
        @NotEmpty List<@NotNull Integer> days,
        @NotNull @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String start,
        @NotNull @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String end) {
}
