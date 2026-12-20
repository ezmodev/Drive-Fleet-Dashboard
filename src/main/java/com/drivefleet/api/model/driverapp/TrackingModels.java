package com.drivefleet.api.model.driverapp;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Tracking bodies the driver app sends (see docs/driver-api-v1.md). Times are epoch milliseconds (UTC). */
public final class TrackingModels {

    private TrackingModels() {
    }

    /** Answer to every tracking write: duplicate = the server already had it, and the phone treats it as sent. */
    public record Accepted(boolean accepted, boolean duplicate) {
        public static final Accepted NEW = new Accepted(true, false);
        public static final Accepted DUPLICATE = new Accepted(true, true);
    }

    public record ShiftStart(@NotNull UUID id, Long vehicleId, @NotNull Long startedAt) {
    }

    public record ShiftEnd(@NotNull Long endedAt) {
    }

    public record TripStart(@NotNull UUID id, @NotNull UUID shiftId, Long vehicleId, @NotNull Long startedAt) {
    }

    public record TripEnd(@NotNull Long endedAt,
                          @PositiveOrZero Double meters,
                          @PositiveOrZero Double litres,
                          @Pattern(regexp = "RATE|MAF|SPEED_DENSITY|NONE") String fuelMethod,
                          @PositiveOrZero @Max(400) Integer maxKmh,
                          @PositiveOrZero Integer harshBrakes,
                          @PositiveOrZero Integer harshAccels,
                          @PositiveOrZero Integer overSpeedCount,
                          @PositiveOrZero Integer overSpeedSeconds,
                          @PositiveOrZero Integer idleSeconds,
                          @Min(0) @Max(100) Integer score) {
    }

    public record Point(@NotNull Long t,
                        @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
                        @NotNull @DecimalMin("-180") @DecimalMax("180") Double lon,
                        Float kmh, Float acc, Float hdg) {
    }

    public record ObdReading(@NotNull Long t, Integer rpm, Float kmh, Float coolantC, Float volts, Float lph,
                             Float fuelPct) {
    }

    public record Event(@NotNull UUID id,
                        @NotBlank @Pattern(regexp = "HARSH_BRAKE|HARSH_ACCEL|SPEEDING|IDLING|FAULT|TRACKING_GAP|CRASH")
                        String type,
                        @NotNull Long t,
                        @DecimalMin("-90") @DecimalMax("90") Double lat,
                        @DecimalMin("-180") @DecimalMax("180") Double lon,
                        Double value,
                        @PositiveOrZero Integer durationSeconds,
                        @Size(max = 10) String code) {
    }

    public record Batch(@NotNull UUID batchId, @NotNull UUID shiftId, Long vehicleId, UUID tripId,
                        @Size(max = 720) List<@Valid @NotNull Point> points,
                        @Size(max = 720) List<@Valid @NotNull ObdReading> obd,
                        @Size(max = 200) List<@Valid @NotNull Event> events) {
    }

    public record Dtc(@NotBlank @Pattern(regexp = "[PCBU][0-9A-F]{4}") String code, Long firstSeenAt,
                      Long lastSeenAt, boolean cleared) {
    }

    public record DtcReport(@NotNull Long vehicleId, @NotNull Long t, boolean mil,
                            @NotNull @Size(max = 100) List<@Valid @NotNull Dtc> codes) {
    }

    public record Heartbeat(@NotNull Long t, UUID shiftId, Long vehicleId,
                            @DecimalMin("-90") @DecimalMax("90") Double lat,
                            @DecimalMin("-180") @DecimalMax("180") Double lon,
                            @Pattern(regexp = "CONNECTED|SEARCHING|OFF|NO_PERMISSION") String bluetooth,
                            @Pattern(regexp = "OK|WEAK|OFF|NO_PERMISSION") String gps,
                            @Min(0) @Max(100) Integer batteryPct, Boolean charging,
                            @Size(max = 40) String appVersion, @PositiveOrZero Integer queueSize,
                            @PositiveOrZero Integer rejected) {
    }
}
